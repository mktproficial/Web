package com.imobiliaria_api;

import com.imobiliaria_api.entity.Cliente;
import com.imobiliaria_api.entity.Imovel;
import com.imobiliaria_api.repository.ClienteRepository;
import com.imobiliaria_api.repository.ImovelRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class Etapa1BugsCriticosTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private ImovelRepository imovelRepository;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void deveCadastrarClienteComTelefoneMascaradoESalvarSomenteDigitos() throws Exception {
        String payload = clientePayload("Maria Silva", "12345678909", "(11) 99999-8888", "maria@exemplo.com");

        mockMvc.perform(post("/clientes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.telefone").value("(11) 99999-8888"));

        entityManager.flush();
        entityManager.clear();

        Cliente salvo = clienteRepository.findAll().stream()
                .filter(c -> "12345678909".equals(c.getCpf()))
                .findFirst()
                .orElseThrow();
        assertThat(salvo.getTelefone()).isEqualTo("11999998888");
    }

    @Test
    void deveCadastrarClienteComTelefoneSemMascaraEFormatarNaSaida() throws Exception {
        String payload = clientePayload("Carlos Souza", "98765432100", "1133334444", "carlos@exemplo.com");

        mockMvc.perform(post("/clientes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.telefone").value("(11) 3333-4444"));

        entityManager.flush();
        entityManager.clear();

        Cliente salvo = clienteRepository.findAll().stream()
                .filter(c -> "98765432100".equals(c.getCpf()))
                .findFirst()
                .orElseThrow();
        assertThat(salvo.getTelefone()).isEqualTo("1133334444");
    }

    @Test
    void deveRetornar400QuandoTelefoneClienteForInvalido() throws Exception {
        String payload = clientePayload("Ana Lima", "11122233344", "12345", "ana@exemplo.com");

        mockMvc.perform(post("/clientes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[0].campo").value("telefone"));

        assertThat(clienteRepository.count()).isZero();
    }

    @Test
    void deveAtualizarClienteEListarEBuscarPorIdComTelefoneFormatado() throws Exception {
        String cadastroPayload = clientePayload("Joao Pereira", "55566677788", "11999998888", "joao@exemplo.com");

        mockMvc.perform(post("/clientes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cadastroPayload))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();

        Integer id = clienteRepository.findAll().stream()
                .filter(c -> "55566677788".equals(c.getCpf()))
                .findFirst()
                .orElseThrow()
                .getId();

        String atualizacaoPayload = clientePayload("Joao Pereira", "55566677788", "(21) 98888-7777", "joao@exemplo.com");

        mockMvc.perform(put("/clientes/{id}", id)
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(atualizacaoPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefone").value("(21) 98888-7777"));

        entityManager.flush();
        entityManager.clear();

        Cliente atualizado = clienteRepository.findById(id).orElseThrow();
        assertThat(atualizado.getTelefone()).isEqualTo("21988887777");

        mockMvc.perform(get("/clientes")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].telefone").value("(21) 98888-7777"));

        mockMvc.perform(get("/clientes/{id}", id)
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefone").value("(21) 98888-7777"));
    }

    @Test
    void deveCadastrarImovelComCepMascaradoEValorMinimoZeroPontoZeroUm() throws Exception {
        String payload = imovelPayload("Av Paulista, 1000", "01310-100", "0.01");

        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cep").value("01310-100"))
                .andExpect(jsonPath("$.valorAluguelSug").value(0.01));

        entityManager.flush();
        entityManager.clear();

        Imovel salvo = imovelRepository.findAll().stream()
                .filter(i -> "Av Paulista, 1000".equals(i.getEndereco()))
                .findFirst()
                .orElseThrow();
        assertThat(salvo.getCep()).isEqualTo("01310100");

        mockMvc.perform(get("/imoveis")
                        .param("cep", "01310-100")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].cep").value("01310-100"));
    }

    @Test
    void deveCadastrarImovelComCepSemMascaraESalvarSomenteDigitos() throws Exception {
        String payload = imovelPayload("Rua Augusta, 500", "01310100", "2500.00");

        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cep").value("01310-100"));

        entityManager.flush();
        entityManager.clear();

        Imovel salvo = imovelRepository.findAll().stream()
                .filter(i -> "Rua Augusta, 500".equals(i.getEndereco()))
                .findFirst()
                .orElseThrow();
        assertThat(salvo.getCep()).isEqualTo("01310100");
    }

    @Test
    void deveRetornar400QuandoCepImovelForInvalido() throws Exception {
        String payload = imovelPayload("Rua Invalida, 10", "1234", "1500.00");

        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[0].campo").value("cep"));

        assertThat(imovelRepository.count()).isZero();
    }

    @Test
    void deveRetornar400QuandoValorAluguelSugForZeroOuNegativo() throws Exception {
        String payloadZero = imovelPayload("Rua Zero, 1", "01310-100", "0.00");
        String payloadNegativo = imovelPayload("Rua Negativa, 2", "01310-100", "-10.00");

        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadZero))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[0].campo").value("valorAluguelSug"));

        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadNegativo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[0].campo").value("valorAluguelSug"));

        assertThat(imovelRepository.count()).isZero();
    }

    @Test
    void deveAtualizarImovelComCepNormalizadoNoBancoEFormatadoNaSaida() throws Exception {
        String cadastroPayload = imovelPayload("Rua Inicial, 100", "01310100", "1800.00");

        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cadastroPayload))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();

        Integer id = imovelRepository.findAll().stream()
                .filter(i -> "Rua Inicial, 100".equals(i.getEndereco()))
                .findFirst()
                .orElseThrow()
                .getId();

        String atualizacaoPayload = imovelPayload("Rua Atualizada, 200", "20040-020", "2200.00");

        mockMvc.perform(put("/imoveis/{id}", id)
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(atualizacaoPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cep").value("20040-020"));

        entityManager.flush();
        entityManager.clear();

        Imovel atualizado = imovelRepository.findById(id).orElseThrow();
        assertThat(atualizado.getCep()).isEqualTo("20040020");
    }

    @Test
    void deveBuscarImoveisPorCepSemMascaraEIgnorarFiltroVazio() throws Exception {
        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(imovelPayload("Av Paulista, 1000", "01310-100", "3000.00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/imoveis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(imovelPayload("Av Rio Branco, 50", "20040-020", "4000.00")))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/imoveis")
                        .param("cep", "01310100")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].cep").value("01310-100"));

        mockMvc.perform(get("/imoveis")
                        .param("cep", "")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2));

        mockMvc.perform(get("/imoveis")
                        .param("cep", "   ")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2));

        mockMvc.perform(get("/imoveis")
                        .param("cep", "---")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2));
    }

    private String clientePayload(String nome, String cpf, String telefone, String email) {
        return """
                {
                  "nomeCliente": "%s",
                  "cpf": "%s",
                  "telefone": "%s",
                  "email": "%s",
                  "dtNascimento": "1990-05-10"
                }
                """.formatted(nome, cpf, telefone, email);
    }

    private String imovelPayload(String endereco, String cep, String valorAluguelSug) {
        return """
                {
                  "tipoImovel": "Apartamento",
                  "endereco": "%s",
                  "cep": "%s",
                  "dormitorios": 2,
                  "banheiros": 1,
                  "suites": 1,
                  "metragem": 70,
                  "valorAluguelSug": %s,
                  "obs": "Teste"
                }
                """.formatted(endereco, cep, valorAluguelSug);
    }
}
