package com.imobiliaria_api.repository;

import com.imobiliaria_api.entity.Imovel;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ImovelRepository extends JpaRepository<Imovel, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Imovel i where i.id = :id")
    Optional<Imovel> buscarPorIdComBloqueio(@Param("id") Integer id);
}