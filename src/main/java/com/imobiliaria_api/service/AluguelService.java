package com.imobiliaria_api.service;

import com.imobiliaria_api.api.dto.input.AluguelRequest;
import com.imobiliaria_api.entity.Aluguel;
import com.imobiliaria_api.entity.Locacao;
import com.imobiliaria_api.entity.LocacaoStatus;
import com.imobiliaria_api.exception.EntidadeNaoEncontradaException;
import com.imobiliaria_api.exception.NegocioException;
import com.imobiliaria_api.repository.AluguelRepository;
import com.imobiliaria_api.repository.LocacaoRepository;
import com.imobiliaria_api.security.AutorizacaoService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class AluguelService {

    private final AluguelRepository repository;
    private final LocacaoRepository locacaoRepository;
    private final AutorizacaoService autorizacaoService;

    public AluguelService(AluguelRepository repository,
                          LocacaoRepository locacaoRepository,
                          AutorizacaoService autorizacaoService) {
        this.repository = repository;
        this.locacaoRepository = locacaoRepository;
        this.autorizacaoService = autorizacaoService;
    }

    @Transactional(readOnly = true)
    public Page<Aluguel> listar(Integer locacaoId, Integer clienteIdRestricao, Pageable pageable) {
        return repository.buscar(locacaoId, clienteIdRestricao, pageable);
    }

    @Transactional(readOnly = true)
    public Aluguel buscarOuFalhar(Integer id) {
        return repository.findById(id)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Aluguel não encontrado"));
    }

    @Transactional
    public Aluguel criar(AluguelRequest request) {
        validarPermissaoStaff("registrar pagamentos");

        // Bloqueia a locação antes de validar status para evitar corrida com encerramento/cancelamento/alteração.
        Locacao locacao = locacaoRepository.buscarPorIdComBloqueio(request.locacaoId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Locação não encontrada"));

        if (statusEfetivo(locacao) != LocacaoStatus.ATIVA) {
            throw new NegocioException("Só é permitido registrar pagamentos para locações ativas");
        }

        validarValor(request.valorPago());

        Aluguel aluguel = new Aluguel();
        aluguel.setLocacao(locacao);
        aluguel.setDtVencimento(request.dtVencimento());
        aluguel.setValorPago(request.valorPago());
        aluguel.setObs(request.obs());
        return repository.save(aluguel);
    }

    @Transactional
    public Aluguel atualizar(Integer id, AluguelRequest request) {
        validarPermissaoStaff("atualizar pagamentos");
        Aluguel aluguel = buscarOuFalhar(id);
        Locacao locacaoVinculada = aluguel.getLocacao();

        // Bloqueia a locação vinculada para manter consistência com transições de estado.
        locacaoRepository.buscarPorIdComBloqueio(locacaoVinculada.getId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Locação não encontrada"));

        if (request.locacaoId() == null || !request.locacaoId().equals(locacaoVinculada.getId())) {
            throw new NegocioException("Não é permitido transferir um pagamento para outra locação");
        }

        if (request.dtVencimento() == null || !request.dtVencimento().equals(aluguel.getDtVencimento())) {
            throw new NegocioException("A data de vencimento do pagamento é imutável");
        }

        if (request.valorPago() == null || comparaDecimal(request.valorPago(), aluguel.getValorPago()) != 0) {
            throw new NegocioException("O valor do pagamento é imutável");
        }

        aluguel.setObs(request.obs());
        return repository.save(aluguel);
    }

    @Transactional
    public void remover(Integer id) {
        buscarOuFalhar(id);
        validarPermissaoStaff("excluir pagamentos");
        throw new NegocioException("Não é permitido excluir fisicamente pagamentos");
    }

    private void validarPermissaoStaff(String acao) {
        if (!autorizacaoService.isAdmin() && !autorizacaoService.isAtendente()) {
            throw new AccessDeniedException("Usuário sem permissão para " + acao);
        }
    }

    private void validarValor(BigDecimal valor) {
        if (valor == null || valor.compareTo(new BigDecimal("0.01")) < 0) {
            throw new NegocioException("O valor pago deve ser maior que 0");
        }
    }

    private int comparaDecimal(BigDecimal a, BigDecimal b) {
        if (a == null && b == null) return 0;
        if (a == null || b == null) return 1;
        return a.compareTo(b);
    }

    private LocacaoStatus statusEfetivo(Locacao locacao) {
        if (locacao.getStatus() != null) return locacao.getStatus();
        return Boolean.TRUE.equals(locacao.getAtivo()) ? LocacaoStatus.ATIVA : LocacaoStatus.INATIVA_LEGADA;
    }
}