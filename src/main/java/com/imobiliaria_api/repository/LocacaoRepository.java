package com.imobiliaria_api.repository;

import com.imobiliaria_api.entity.Locacao;
import com.imobiliaria_api.entity.LocacaoStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface LocacaoRepository extends JpaRepository<Locacao, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Locacao l where l.id = :id")
    Optional<Locacao> buscarPorIdComBloqueio(@Param("id") Integer id);

    @Query("""
            select l from Locacao l
            where (:clienteId is null or l.cliente.id = :clienteId)
              and (:ativo is null or l.ativo = :ativo)
              and (:nome is null or lower(l.cliente.nome) like lower(concat('%', cast(:nome as string), '%')))
            """)
    Page<Locacao> buscar(@Param("clienteId") Integer clienteId,
                         @Param("nome") String nome,
                         @Param("ativo") Boolean ativo,
                         Pageable pageable);

    @Query("""
            select (count(l) > 0) from Locacao l
            where l.imovel.id = :imovelId
              and l.ativo = true
              and l.dataInicio <= :dataFim
              and l.dataFim >= :dataInicio
              and (:ignorarId is null or l.id <> :ignorarId)
            """)
    boolean existeSobreposicao(@Param("imovelId") Integer imovelId,
                               @Param("dataInicio") LocalDate dataInicio,
                               @Param("dataFim") LocalDate dataFim,
                               @Param("ignorarId") Integer ignorarId);

    @Query("""
            select (count(l) > 0) from Locacao l
            where l.imovel.id = :imovelId
              and l.cliente.id = :clienteId
              and l.status = :status
              and l.dataInicio <= :dataFim
              and l.dataFim >= :dataInicio
              and (:ignorarId is null or l.id <> :ignorarId)
            """)
    boolean existeSolicitacaoPendenteSobreposta(@Param("imovelId") Integer imovelId,
                                                @Param("clienteId") Integer clienteId,
                                                @Param("status") LocacaoStatus status,
                                                @Param("dataInicio") LocalDate dataInicio,
                                                @Param("dataFim") LocalDate dataFim,
                                                @Param("ignorarId") Integer ignorarId);
}