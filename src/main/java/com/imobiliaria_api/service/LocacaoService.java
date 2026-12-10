package com.imobiliaria_api.service;

import com.imobiliaria_api.api.dto.input.LocacaoRequest;
import com.imobiliaria_api.entity.Cliente;
import com.imobiliaria_api.entity.Imovel;
import com.imobiliaria_api.entity.Locacao;
import com.imobiliaria_api.entity.LocacaoStatus;
import com.imobiliaria_api.exception.EntidadeNaoEncontradaException;
import com.imobiliaria_api.exception.NegocioException;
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

@Service
public class LocacaoService {

    private final LocacaoRepository repository;
    private final ImovelRepository imovelRepository;
    private final ClienteRepository clienteRepository;
    private final AutorizacaoService autorizacaoService;
    private final BigDecimal multaPadrao;
    private final Integer diaVencimentoPadrao;

    public LocacaoService(LocacaoRepository repository,
                          ImovelRepository imovelRepository,
                          ClienteRepository clienteRepository,
                          AutorizacaoService autorizacaoService,
                          @Value("${app.locacao.multa-padrao}") BigDecimal multaPadrao,
                          @Value("${app.locacao.dia-vencimento-padrao}") Integer diaVencimentoPadrao) {
        this.repository = repository;
        this.imovelRepository = imovelRepository;
        this.clienteRepository = clienteRepository;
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
            locacao.setStatus(LocacaoStatus.PENDENTE);
            locacao.setAtivo(false);
        } else {
            locacao.setStatus(LocacaoStatus.ATIVA);
            locacao.setAtivo(true);
        }

        return repository.save(locacao);
    }

    @Transactional
    public Locacao salvar(Locacao locacao) {
        validarPeriodo(locacao);

        if (locacao.getAtivo() == null) {
            locacao.setAtivo(true);
        }

        if (Boolean.TRUE.equals(locacao.getAtivo())) {
            validarDisponibilidade(locacao);
        }

        return repository.save(locacao);
    }

    @Transactional
    public Locacao alterarAtivacao(Integer id, boolean ativo) {
        Locacao locacao = buscarOuFalhar(id);

        if (ativo) {
            validarDisponibilidade(locacao);
        }

        locacao.setAtivo(ativo);
        return locacao;
    }

    @Transactional
    public void remover(Integer id) {
        Locacao locacao = buscarOuFalhar(id);
        repository.delete(locacao);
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

    private void validarDisponibilidade(Locacao locacao) {
        validarDisponibilidadeAtiva(locacao.getImovel().getId(), locacao.getDataInicio(), locacao.getDataFim(), locacao.getId());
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
}