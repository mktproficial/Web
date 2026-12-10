package com.imobiliaria_api.service;

import com.imobiliaria_api.api.dto.input.LocacaoRequest;
import com.imobiliaria_api.entity.Cliente;
import com.imobiliaria_api.entity.Imovel;
import com.imobiliaria_api.entity.Locacao;
import com.imobiliaria_api.entity.LocacaoStatus;
import com.imobiliaria_api.exception.EntidadeNaoEncontradaException;
import com.imobiliaria_api.exception.NegocioException;
import com.imobiliaria_api.repository.AluguelRepository;
import com.imobiliaria_api.repository.ClienteRepository;
import com.imobiliaria_api.repository.ImovelRepository;
import com.imobiliaria_api.repository.LocacaoRepository;
import com.imobiliaria_api.security.AutorizacaoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

@Service
public class LocacaoService {

    private final LocacaoRepository repository;
    private final ImovelRepository imovelRepository;
    private final ClienteRepository clienteRepository;
    private final AluguelRepository aluguelRepository;
    private final AutorizacaoService autorizacaoService;
    private final BigDecimal multaPadrao;
    private final Integer diaVencimentoPadrao;

    public LocacaoService(LocacaoRepository repository,
                          ImovelRepository imovelRepository,
                          ClienteRepository clienteRepository,
                          AluguelRepository aluguelRepository,
                          AutorizacaoService autorizacaoService,
                          @Value("${app.locacao.multa-padrao}") BigDecimal multaPadrao,
                          @Value("${app.locacao.dia-vencimento-padrao}") Integer diaVencimentoPadrao) {
        this.repository = repository;
        this.imovelRepository = imovelRepository;
        this.clienteRepository = clienteRepository;
        this.aluguelRepository = aluguelRepository;
        this.autorizacaoService = autorizacaoService;
        this.multaPadrao = multaPadrao;
        this.diaVencimentoPadrao = diaVencimentoPadrao;
    }

    @Transactional(readOnly = true)
    public Page<Locacao> listar(Integer clienteIdRestricao, String nomeInquilino, Boolean ativo, Pageable pageable) {
        return repository.buscar(clienteIdRestricao, nomeInquilino, ativo, pageable);
    }

    @Transactional(readOnly = true)
    public Locacao buscarOuFalhar(Integer id) {
        return repository.findById(id)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Locação não encontrada"));
    }

    @Transactional
    public Locacao criar(LocacaoRequest request) {
        boolean cliente = autorizacaoService.isCliente();
        boolean staff = autorizacaoService.isAdmin() || autorizacaoService.isAtendente();

        if (!cliente && !staff) {
            throw new AccessDeniedException("Usuário sem permissão para criar locação");
        }

        Imovel imovel = imovelRepository.buscarPorIdComBloqueio(request.imovelId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Imóvel não encontrado"));

        Cliente inquilino = resolverInquilino(request.inquilinoId(), cliente);

        validarPeriodo(request.dataInicio(), request.dataFim());
        validarDataInicioParaCliente(request.dataInicio(), cliente);

        BigDecimal valorAluguel = resolverValorAluguel(request.valorAluguel(), imovel.getValorAluguelSug(), cliente);
        BigDecimal percMulta = resolverMulta(request.percMulta(), cliente);
        Integer diaVencimento = resolverDiaVencimento(request.diaVencimento(), cliente);

        if (cliente) {
            validarSolicitacaoPendenteDuplicada(imovel.getId(), inquilino.getId(), request.dataInicio(), request.dataFim(), null);
        } else {
            validarDisponibilidadeAtiva(imovel.getId(), request.dataInicio(), request.dataFim(), null);
        }

        Locacao locacao = new Locacao();
        locacao.setImovel(imovel);
        locacao.setCliente(inquilino);
        locacao.setDataInicio(request.dataInicio());
        locacao.setDataFim(request.dataFim());
        locacao.setDataVencimento(diaVencimento);
        locacao.setPercMulta(percMulta);
        locacao.setValorAluguel(valorAluguel);
        locacao.setObs(request.obs());

        if (cliente) {
            aplicarStatus(locacao, LocacaoStatus.PENDENTE);
        } else {
            aplicarStatus(locacao, LocacaoStatus.ATIVA);
        }

        return repository.save(locacao);
    }

    @Transactional
    public Locacao atualizar(Integer id, LocacaoRequest request) {
        boolean staff = autorizacaoService.isAdmin() || autorizacaoService.isAtendente();
        if (!staff) {
            throw new AccessDeniedException("Usuário sem permissão para atualizar locação");
        }

        // Bloqueia a locação antes de verificar pagamentos/status para evitar corrida com criação de pagamento.
        Locacao locacao = buscarOuFalharComBloqueio(id);
        LocacaoStatus statusAtual = statusEfetivo(locacao);

        if (statusAtual == LocacaoStatus.ENCERRADA || statusAtual == LocacaoStatus.CANCELADA || statusAtual == LocacaoStatus.INATIVA_LEGADA) {
            throw new NegocioException("Não é permitido alterar uma locação encerrada, cancelada ou inativa legada");
        }

        Imovel imovelSolicitado = imovelRepository.findById(request.imovelId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Imóvel não encontrado"));
        Cliente inquilinoSolicitado = clienteRepository.findById(request.inquilinoId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Cliente não encontrado"));

        validarPeriodo(request.dataInicio(), request.dataFim());

        boolean possuiPagamentos = aluguelRepository.existsByLocacaoId(locacao.getId());
        if (possuiPagamentos) {
            validarImutabilidadeContratual(locacao, request, imovelSolicitado, inquilinoSolicitado);
            locacao.setObs(request.obs());
            return repository.save(locacao);
        }

        // Sem pagamentos: bloqueia imóvel antes de checar conflito/atualizar (ordem: locação já bloqueada -> imóvel).
        Imovel imovelBloqueado = imovelRepository.buscarPorIdComBloqueio(request.imovelId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Imóvel não encontrado"));

        // Campos opcionais omitidos preservam o valor atual do contrato (não reaplica padrões de criação).
        BigDecimal valorAluguel = request.valorAluguel() != null ? request.valorAluguel() : locacao.getValorAluguel();
        BigDecimal percMulta = request.percMulta() != null ? request.percMulta() : locacao.getPercMulta();
        Integer diaVencimento = request.diaVencimento() != null ? request.diaVencimento() : locacao.getDataVencimento();

        if (statusAtual == LocacaoStatus.ATIVA) {
            validarDisponibilidadeAtiva(imovelBloqueado.getId(), request.dataInicio(), request.dataFim(), locacao.getId());
        } else if (statusAtual == LocacaoStatus.PENDENTE) {
            validarSolicitacaoPendenteDuplicada(imovelBloqueado.getId(), inquilinoSolicitado.getId(), request.dataInicio(), request.dataFim(), locacao.getId());
        }

        locacao.setImovel(imovelBloqueado);
        locacao.setCliente(inquilinoSolicitado);
        locacao.setDataInicio(request.dataInicio());
        locacao.setDataFim(request.dataFim());
        locacao.setDataVencimento(diaVencimento);
        locacao.setPercMulta(percMulta);
        locacao.setValorAluguel(valorAluguel);
        locacao.setObs(request.obs());
        sincronizarAtivoComStatus(locacao, statusAtual);

        return repository.save(locacao);
    }

    @Transactional
    public Locacao aprovar(Integer id) {
        validarPermissaoStaff("aprovar locação");
        Locacao locacao = buscarOuFalharComBloqueio(id);
        LocacaoStatus statusAtual = statusEfetivo(locacao);
        if (statusAtual != LocacaoStatus.PENDENTE) {
            throw new NegocioException("Somente locações pendentes podem ser aprovadas");
        }

        // Ordem de lock: locação (já bloqueada) -> imóvel, para reduzir deadlock com criação.
        imovelRepository.buscarPorIdComBloqueio(locacao.getImovel().getId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Imóvel não encontrado"));

        validarDisponibilidadeAtiva(locacao.getImovel().getId(), locacao.getDataInicio(), locacao.getDataFim(), locacao.getId());
        aplicarStatus(locacao, LocacaoStatus.ATIVA);
        return repository.save(locacao);
    }

    @Transactional
    public Locacao encerrar(Integer id) {
        validarPermissaoStaff("encerrar locação");
        Locacao locacao = buscarOuFalharComBloqueio(id);
        LocacaoStatus statusAtual = statusEfetivo(locacao);
        if (statusAtual != LocacaoStatus.ATIVA) {
            throw new NegocioException("Somente locações ativas podem ser encerradas");
        }
        aplicarStatus(locacao, LocacaoStatus.ENCERRADA);
        return repository.save(locacao);
    }

    @Transactional
    public Locacao cancelar(Integer id) {
        validarPermissaoStaff("cancelar locação");
        Locacao locacao = buscarOuFalharComBloqueio(id);
        LocacaoStatus statusAtual = statusEfetivo(locacao);
        if (statusAtual != LocacaoStatus.PENDENTE && statusAtual != LocacaoStatus.ATIVA) {
            throw new NegocioException("Somente locações pendentes ou ativas podem ser canceladas");
        }
        aplicarStatus(locacao, LocacaoStatus.CANCELADA);
        return repository.save(locacao);
    }

    @Transactional
    public Locacao alterarAtivacao(Integer id, Boolean ativo) {
        validarPermissaoStaff("alterar ativação da locação");
        // Compatibilidade com endpoint legado: true => aprovar/ativar conforme estado; false => encerrar/cancelar conforme estado.
        if (Boolean.TRUE.equals(ativo)) {
            Locacao locacao = buscarOuFalharComBloqueio(id);
            LocacaoStatus status = statusEfetivo(locacao);
            if (status == LocacaoStatus.ATIVA) {
                sincronizarAtivoComStatus(locacao, status);
                return locacao;
            }
            if (status == LocacaoStatus.PENDENTE) {
                // Reaproveita lógica transacional de aprovação com lock/revalidação.
                imovelRepository.buscarPorIdComBloqueio(locacao.getImovel().getId())
                        .orElseThrow(() -> new EntidadeNaoEncontradaException("Imóvel não encontrado"));
                validarDisponibilidadeAtiva(locacao.getImovel().getId(), locacao.getDataInicio(), locacao.getDataFim(), locacao.getId());
                aplicarStatus(locacao, LocacaoStatus.ATIVA);
                return repository.save(locacao);
            }
            throw new NegocioException("Não é possível ativar uma locação encerrada, cancelada ou inativa legada");
        }

        Locacao locacao = buscarOuFalharComBloqueio(id);
        LocacaoStatus status = statusEfetivo(locacao);
        if (status == LocacaoStatus.ATIVA) {
            aplicarStatus(locacao, LocacaoStatus.ENCERRADA);
            return repository.save(locacao);
        }
        if (status == LocacaoStatus.PENDENTE) {
            aplicarStatus(locacao, LocacaoStatus.CANCELADA);
            return repository.save(locacao);
        }
        if (status == LocacaoStatus.ENCERRADA || status == LocacaoStatus.CANCELADA || status == LocacaoStatus.INATIVA_LEGADA) {
            sincronizarAtivoComStatus(locacao, status);
            return repository.save(locacao);
        }
        throw new NegocioException("Transição de ativação inválida");
    }

    @Transactional
    public void remover(Integer id) {
        if (!autorizacaoService.isAdmin()) {
            throw new AccessDeniedException("Apenas administradores podem remover locações");
        }
        // Bloqueia a locação para evitar corrida com criação de pagamento.
        Locacao locacao = buscarOuFalharComBloqueio(id);
        if (aluguelRepository.existsByLocacaoId(locacao.getId())) {
            throw new NegocioException("Não é permitido excluir fisicamente uma locação que possui pagamentos");
        }
        repository.delete(locacao);
    }

    private Locacao buscarOuFalharComBloqueio(Integer id) {
        return repository.buscarPorIdComBloqueio(id)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Locação não encontrada"));
    }

    private void validarPermissaoStaff(String acao) {
        if (!autorizacaoService.isAdmin() && !autorizacaoService.isAtendente()) {
            throw new AccessDeniedException("Usuário sem permissão para " + acao);
        }
    }

    private Cliente resolverInquilino(Integer inquilinoId, boolean cliente) {
        if (cliente) {
            Integer clienteIdAutenticado = autorizacaoService.clienteIdAtual();
            if (clienteIdAutenticado == null) {
                throw new AccessDeniedException("Usuário CLIENTE sem vínculo com um cliente");
            }
            if (!clienteIdAutenticado.equals(inquilinoId)) {
                throw new AccessDeniedException("Você não tem permissão para cadastrar locação para outro cliente");
            }
            return clienteRepository.findById(clienteIdAutenticado)
                    .orElseThrow(() -> new EntidadeNaoEncontradaException("Cliente não encontrado"));
        }

        return clienteRepository.findById(inquilinoId)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Cliente não encontrado"));
    }

    private void validarDataInicioParaCliente(LocalDate dataInicio, boolean cliente) {
        if (cliente && dataInicio.isBefore(LocalDate.now())) {
            throw new NegocioException("Clientes não podem criar locações com data de início retroativa");
        }
    }

    private BigDecimal resolverValorAluguel(BigDecimal valorInformado, BigDecimal valorSugerido, boolean cliente) {
        if (valorInformado == null) {
            return valorSugerido;
        }
        if (cliente && valorInformado.compareTo(valorSugerido) != 0) {
            throw new NegocioException("Clientes devem utilizar o valor de aluguel sugerido para o imóvel");
        }
        return valorInformado;
    }

    private BigDecimal resolverMulta(BigDecimal multaInformada, boolean cliente) {
        if (multaInformada == null) {
            return multaPadrao;
        }
        if (cliente && multaInformada.compareTo(multaPadrao) != 0) {
            throw new NegocioException("Clientes devem utilizar o percentual de multa padrão");
        }
        return multaInformada;
    }

    private Integer resolverDiaVencimento(Integer diaInformado, boolean cliente) {
        if (diaInformado == null) {
            return diaVencimentoPadrao;
        }
        if (cliente && !diaInformado.equals(diaVencimentoPadrao)) {
            throw new NegocioException("Clientes devem utilizar o dia de vencimento padrão");
        }
        return diaInformado;
    }

    private void validarDisponibilidadeAtiva(Integer imovelId, LocalDate dataInicio, LocalDate dataFim, Integer ignorarId) {
        if (repository.existeSobreposicao(imovelId, dataInicio, dataFim, ignorarId)) {
            throw new NegocioException("O imóvel já possui uma locação ativa no período informado");
        }
    }

    private void validarSolicitacaoPendenteDuplicada(Integer imovelId, Integer clienteId, LocalDate dataInicio, LocalDate dataFim, Integer ignorarId) {
        if (repository.existeSolicitacaoPendenteSobreposta(imovelId, clienteId, LocacaoStatus.PENDENTE, dataInicio, dataFim, ignorarId)) {
            throw new NegocioException("Já existe uma solicitação pendente sobreposta para este cliente e imóvel");
        }
    }

    private void validarImutabilidadeContratual(Locacao locacao, LocacaoRequest request, Imovel imovelSolicitado, Cliente inquilinoSolicitado) {
        // Campos obrigatórios do DTO devem continuar identificando o mesmo contrato.
        if (!Objects.equals(locacao.getImovel().getId(), imovelSolicitado.getId())
                || !Objects.equals(locacao.getCliente().getId(), inquilinoSolicitado.getId())
                || !Objects.equals(locacao.getDataInicio(), request.dataInicio())
                || !Objects.equals(locacao.getDataFim(), request.dataFim())) {
            throw new NegocioException("Locação com pagamentos só permite alteração da observação");
        }
        // Campos opcionais omitidos preservam o valor atual; se enviados, devem ser idênticos.
        if (request.diaVencimento() != null && !Objects.equals(locacao.getDataVencimento(), request.diaVencimento())) {
            throw new NegocioException("Locação com pagamentos só permite alteração da observação");
        }
        if (request.percMulta() != null && comparaDecimal(locacao.getPercMulta(), request.percMulta()) != 0) {
            throw new NegocioException("Locação com pagamentos só permite alteração da observação");
        }
        if (request.valorAluguel() != null && comparaDecimal(locacao.getValorAluguel(), request.valorAluguel()) != 0) {
            throw new NegocioException("Locação com pagamentos só permite alteração da observação");
        }
    }

    private int comparaDecimal(BigDecimal atual, BigDecimal informado) {
        if (atual == null && informado == null) return 0;
        if (atual == null || informado == null) return 1;
        return atual.compareTo(informado);
    }

    private void validarPeriodo(Locacao locacao) {
        validarPeriodo(locacao.getDataInicio(), locacao.getDataFim());
    }

    private void validarPeriodo(LocalDate dataInicio, LocalDate dataFim) {
        if (dataInicio == null || dataFim == null) {
            throw new NegocioException("As datas de início e fim são obrigatórias");
        }
        if (!dataFim.isAfter(dataInicio)) {
            throw new NegocioException("A data de fim deve ser posterior à data de início");
        }
    }

    private void aplicarStatus(Locacao locacao, LocacaoStatus status) {
        locacao.setStatus(status);
        sincronizarAtivoComStatus(locacao, status);
    }

    private void sincronizarAtivoComStatus(Locacao locacao, LocacaoStatus status) {
        locacao.setAtivo(status == LocacaoStatus.ATIVA);
    }

    private LocacaoStatus statusEfetivo(Locacao locacao) {
        LocacaoStatus efetivo = locacao.statusEfetivo();
        // Compatibilidade legada: materializa status/sincroniza ativo de forma consistente.
        if (locacao.getStatus() == null) {
            locacao.setStatus(efetivo);
        }
        sincronizarAtivoComStatus(locacao, efetivo);
        return efetivo;
    }
}