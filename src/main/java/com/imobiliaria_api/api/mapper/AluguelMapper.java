package com.imobiliaria_api.api.mapper;

import com.imobiliaria_api.api.dto.input.AluguelRequest;
import com.imobiliaria_api.api.dto.output.AluguelResponse;
import com.imobiliaria_api.entity.Aluguel;
import com.imobiliaria_api.entity.Locacao;
import org.springframework.stereotype.Component;

@Component
public class AluguelMapper {

    public Aluguel paraEntidade(AluguelRequest request, Locacao locacao) {
        Aluguel aluguel = new Aluguel();
        aluguel.setLocacao(locacao);
        aluguel.setDtVencimento(request.dtVencimento());
        aluguel.setValorPago(request.valorPago());
        aluguel.setObs(request.obs());
        return aluguel;
    }

    public void atualizarObservacao(Aluguel aluguel, String obs) {
        aluguel.setObs(obs);
    }

    public AluguelResponse paraResponse(Aluguel aluguel) {
        return new AluguelResponse(
                aluguel.getId(),
                aluguel.getLocacao().getId(),
                aluguel.getDtVencimento(),
                aluguel.getValorPago(),
                aluguel.getObs()
        );
    }
}