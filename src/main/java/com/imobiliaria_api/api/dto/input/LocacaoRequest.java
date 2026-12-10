package com.imobiliaria_api.api.dto.input;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LocacaoRequest(

        @NotNull(message = "O im??vel ? obrigat??rio")
        @Positive(message = "O id do im??vel deve ser positivo")
        Integer imovelId,

        @NotNull(message = "O inquilino ? obrigat??rio")
        @Positive(message = "O id do inquilino deve ser positivo")
        Integer inquilinoId,

        @NotNull(message = "A data de in??cio ? obrigat??ria")
        LocalDate dataInicio,

        @NotNull(message = "A data de fim ? obrigat??ria")
        LocalDate dataFim,

        @Min(value = 1, message = "O dia de vencimento deve estar entre 1 e 28")
        @Max(value = 28, message = "O dia de vencimento deve estar entre 1 e 28")
        Integer diaVencimento,

        @DecimalMin(value = "0.0", message = "O percentual de multa deve ser maior ou igual a 0")
        @DecimalMax(value = "100.0", message = "O percentual de multa deve ser no moximo 100")
        @Digits(integer = 3, fraction = 2, message = "O percentual de multa deve ter no moximo 3 d??gitos inteiros e 2 decimais")
        BigDecimal percMulta,

        @DecimalMin(value = "0.01", message = "O valor do aluguel deve ser maior que 0")
        @Digits(integer = 8, fraction = 2, message = "O valor do aluguel deve ter no moximo 8 d??gitos inteiros e 2 decimais")
        BigDecimal valorAluguel,

        @Size(max = 1000, message = "A observa??uo deve ter no moximo 1000 caracteres")
        String obs
) {
}