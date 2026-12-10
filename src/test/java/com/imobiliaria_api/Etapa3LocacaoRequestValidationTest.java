package com.imobiliaria_api;

import com.imobiliaria_api.api.dto.input.LocacaoRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class Etapa3LocacaoRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setupValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void deveAceitarCamposOpcionaisNulosNoPayloadDeLocacao() {
        LocacaoRequest request = new LocacaoRequest(
                1,
                2,
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31),
                null,
                null,
                null,
                "Teste"
        );

        Set<ConstraintViolation<LocacaoRequest>> violacoes = validator.validate(request);

        assertThat(violacoes).isEmpty();
    }

    @Test
    void deveAceitarDiaVencimentoNosLimitesDe1a28() {
        LocacaoRequest dia1 = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 1, new BigDecimal("10.00"), new BigDecimal("2000.00"), "Teste");
        LocacaoRequest dia28 = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 28, new BigDecimal("10.00"), new BigDecimal("2000.00"), "Teste");

        assertThat(validator.validate(dia1)).isEmpty();
        assertThat(validator.validate(dia28)).isEmpty();
    }

    @Test
    void deveRejeitarDiaVencimentoForaDoIntervalo1a28() {
        LocacaoRequest dia0 = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 0, new BigDecimal("10.00"), new BigDecimal("2000.00"), "Teste");
        LocacaoRequest dia29 = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 29, new BigDecimal("10.00"), new BigDecimal("2000.00"), "Teste");

        assertThat(validator.validate(dia0)).extracting(v -> v.getPropertyPath().toString()).contains("diaVencimento");
        assertThat(validator.validate(dia29)).extracting(v -> v.getPropertyPath().toString()).contains("diaVencimento");
    }

    @Test
    void deveValidarIntervaloDaMultaDe0a100() {
        LocacaoRequest multa0 = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, new BigDecimal("0.00"), new BigDecimal("2000.00"), "Teste");
        LocacaoRequest multa100 = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, new BigDecimal("100.00"), new BigDecimal("2000.00"), "Teste");
        LocacaoRequest multaAcima = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, new BigDecimal("100.01"), new BigDecimal("2000.00"), "Teste");
        LocacaoRequest multaNegativa = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, new BigDecimal("-0.01"), new BigDecimal("2000.00"), "Teste");

        assertThat(validator.validate(multa0)).isEmpty();
        assertThat(validator.validate(multa100)).isEmpty();
        assertThat(validator.validate(multaAcima)).extracting(v -> v.getPropertyPath().toString()).contains("percMulta");
        assertThat(validator.validate(multaNegativa)).extracting(v -> v.getPropertyPath().toString()).contains("percMulta");
    }

    @Test
    void deveRejeitarValorAluguelInferiorAZeroPontoZeroUm() {
        LocacaoRequest valorZero = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, new BigDecimal("10.00"), new BigDecimal("0.00"), "Teste");
        LocacaoRequest valorNegativo = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, new BigDecimal("10.00"), new BigDecimal("-1.00"), "Teste");
        LocacaoRequest valorMinimo = new LocacaoRequest(1, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, new BigDecimal("10.00"), new BigDecimal("0.01"), "Teste");

        assertThat(validator.validate(valorZero)).extracting(v -> v.getPropertyPath().toString()).contains("valorAluguel");
        assertThat(validator.validate(valorNegativo)).extracting(v -> v.getPropertyPath().toString()).contains("valorAluguel");
        assertThat(validator.validate(valorMinimo)).isEmpty();
    }
}