package com.imobiliaria_api;

import com.imobiliaria_api.entity.Cliente;
import com.imobiliaria_api.entity.Imovel;
import com.imobiliaria_api.entity.Locacao;
import com.imobiliaria_api.entity.LocacaoStatus;
import com.imobiliaria_api.repository.ClienteRepository;
import com.imobiliaria_api.repository.ImovelRepository;
import com.imobiliaria_api.repository.LocacaoRepository;
import com.imobiliaria_api.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class Etapa3LocacaoCriacaoTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private ImovelRepository imovelRepository;

    @Autowired
    private LocacaoRepository locacaoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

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
    void clienteOmitindoCamposOpcionaisAplicaPadroes() throws Exception {
        registrarCliente("cliente.padrao", "11111111111", "Cliente Padrao", "padrao@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.padrao").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Padrao, 1", "01001000", "2500.00");

        MvcResult result = mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.padrao", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(6).toString(), null, null, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(false))
                .andExpect(jsonPath("$.valorAluguel").value(2500.00))
                .andExpect(jsonPath("$.percMulta").value(10.00))
                .andExpect(jsonPath("$.diaVencimento").value(10))
                .andReturn();

        Locacao salva = locacaoRepository.findById(extrairId(result)).orElseThrow();
        assertThat(salva.getStatus()).isEqualTo(LocacaoStatus.PENDENTE);
        assertThat(salva.getAtivo()).isFalse();
        assertThat(salva.getValorAluguel()).isEqualByComparingTo("2500.00");
        assertThat(salva.getPercMulta()).isEqualByComparingTo("10.00");
        assertThat(salva.getDataVencimento()).isEqualTo(10);
    }

    @Test
    void clienteEnviandoValoresIguaisAosPadroesEhAceito() throws Exception {
        registrarCliente("cliente.igual", "22222222222", "Cliente Igual", "igual@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.igual").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Igual, 2", "01002000", "1800.00");

        MvcResult result = mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.igual", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().toString(), LocalDate.now().plusMonths(3).toString(), 10, "10.00", "1800.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(false))
                .andReturn();

        Locacao salva = locacaoRepository.findById(extrairId(result)).orElseThrow();
        assertThat(salva.getStatus()).isEqualTo(LocacaoStatus.PENDENTE);
        assertThat(salva.getAtivo()).isFalse();
        assertThat(salva.getValorAluguel()).isEqualByComparingTo("1800.00");
        assertThat(salva.getPercMulta()).isEqualByComparingTo("10.00");
        assertThat(salva.getDataVencimento()).isEqualTo(10);
    }

    @Test
    void clienteEnviandoMultaDiferenteDeveRetornar422() throws Exception {
        registrarCliente("cliente.multa", "33333333333", "Cliente Multa", "multa@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.multa").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Multa, 3", "01003000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.multa", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(3).toString(), 10, "2.50", "1500.00")))
                .andExpect(status().isUnprocessableContent());

        assertThat(locacaoRepository.count()).isZero();
    }

    @Test
    void clienteEnviandoVencimentoDiferenteDeveRetornar422() throws Exception {
        registrarCliente("cliente.venc", "44444444444", "Cliente Venc", "venc@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.venc").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Venc, 4", "01004000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.venc", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(3).toString(), 15, "10.00", "1500.00")))
                .andExpect(status().isUnprocessableContent());

        assertThat(locacaoRepository.count()).isZero();
    }

    @Test
    void clienteEnviandoAluguelDiferenteDoSugeridoDeveRetornar422() throws Exception {
        registrarCliente("cliente.valor", "55555555555", "Cliente Valor", "valor@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.valor").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Valor, 5", "01005000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.valor", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(3).toString(), 10, "10.00", "1000.00")))
                .andExpect(status().isUnprocessableContent());

        assertThat(locacaoRepository.count()).isZero();
    }

    @Test
    void clienteNaoPodeCriarLocacaoRetroativa() throws Exception {
        registrarCliente("cliente.retro", "66666666666", "Cliente Retro", "retro@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.retro").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Retro, 6", "01006000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.retro", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().minusDays(1).toString(), LocalDate.now().plusMonths(3).toString(), 10, "10.00", "1500.00")))
                .andExpect(status().isUnprocessableContent());

        assertThat(locacaoRepository.count()).isZero();
    }

    @Test
    void clientePodeCriarLocacaoComInicioHojeOuFuturo() throws Exception {
        registrarCliente("cliente.hoje", "77777777777", "Cliente Hoje", "hoje@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.hoje").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Hoje, 7", "01007000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.hoje", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().toString(), LocalDate.now().plusMonths(1).toString(), null, null, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(false))
                .andExpect(jsonPath("$.valorAluguel").value(1500.00))
                .andExpect(jsonPath("$.percMulta").value(10.00))
                .andExpect(jsonPath("$.diaVencimento").value(10));

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.hoje", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().plusMonths(2).toString(), LocalDate.now().plusMonths(4).toString(), null, null, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(false));

        assertThat(locacaoRepository.count()).isEqualTo(2);
        assertThat(locacaoRepository.findAll())
                .allMatch(l -> l.getStatus() == LocacaoStatus.PENDENTE && Boolean.FALSE.equals(l.getAtivo()));
    }

    @Test
    void clienteNaoPodeCriarLocacaoParaOutroInquilino() throws Exception {
        registrarCliente("cliente.dono", "88888888888", "Cliente Dono", "dono@exemplo.com");
        Cliente outro = salvarCliente("Outro Cliente", "99999999999", "11999999999", "outrocliente@exemplo.com");
        Imovel imovel = salvarImovel("Rua Outro, 8", "01008000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.dono", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), outro.getId(), LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(3).toString(), 10, "10.00", "1500.00")))
                .andExpect(status().isForbidden());

        assertThat(locacaoRepository.count()).isZero();
    }

    @Test
    void adminPodeNegociarValoresECriarRetroativaAtiva() throws Exception {
        Cliente cliente = salvarCliente("Cliente Admin", "10101010101", "11910101010", "admincli@exemplo.com");
        Imovel imovel = salvarImovel("Rua Admin, 9", "01009000", "3000.00");

        MvcResult result = mockMvc.perform(post("/locacoes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2020-01-01", "2020-12-31", 15, "5.00", "2800.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.diaVencimento").value(15))
                .andExpect(jsonPath("$.percMulta").value(5.00))
                .andExpect(jsonPath("$.valorAluguel").value(2800.00))
                .andReturn();

        Locacao salva = locacaoRepository.findById(extrairId(result)).orElseThrow();
        assertThat(salva.getStatus()).isEqualTo(LocacaoStatus.ATIVA);
        assertThat(salva.getAtivo()).isTrue();
        assertThat(salva.getPercMulta()).isEqualByComparingTo("5.00");
        assertThat(salva.getDataVencimento()).isEqualTo(15);
        assertThat(salva.getValorAluguel()).isEqualByComparingTo("2800.00");
    }

    @Test
    void adminOmitindoValoresAplicaPadroesEValorSugerido() throws Exception {
        Cliente cliente = salvarCliente("Cliente Default", "12121212121", "11912121212", "default@exemplo.com");
        Imovel imovel = salvarImovel("Rua Default, 10", "01010000", "3200.00");

        MvcResult result = mockMvc.perform(post("/locacoes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2020-01-01", "2020-12-31", null, null, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.diaVencimento").value(10))
                .andExpect(jsonPath("$.percMulta").value(10.00))
                .andExpect(jsonPath("$.valorAluguel").value(3200.00))
                .andReturn();

        Locacao salva = locacaoRepository.findById(extrairId(result)).orElseThrow();
        assertThat(salva.getStatus()).isEqualTo(LocacaoStatus.ATIVA);
        assertThat(salva.getAtivo()).isTrue();
        assertThat(salva.getValorAluguel()).isEqualByComparingTo("3200.00");
        assertThat(salva.getPercMulta()).isEqualByComparingTo("10.00");
        assertThat(salva.getDataVencimento()).isEqualTo(10);
    }

    @Test
    void periodoInvalidoDeveRetornar422() throws Exception {
        Cliente cliente = salvarCliente("Cliente Periodo", "13131313131", "11913131313", "periodo@exemplo.com");
        Imovel imovel = salvarImovel("Rua Periodo, 11", "01011000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2026-05-10", "2026-05-10", 10, "10.00", "1500.00")))
                .andExpect(status().isUnprocessableContent());

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2026-05-10", "2026-05-09", 10, "10.00", "1500.00")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void mesmoClienteNaoPodeCriarSolicitacaoPendenteSobreposta() throws Exception {
        registrarCliente("cliente.sobre", "14141414141", "Cliente Sobre", "sobre@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cliente.sobre").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua Sobre, 12", "01012000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.sobre", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(3).toString(), null, null, null)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.sobre", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteId, LocalDate.now().plusMonths(2).toString(), LocalDate.now().plusMonths(5).toString(), null, null, null)))
                .andExpect(status().isUnprocessableContent());

        assertThat(locacaoRepository.count()).isEqualTo(1);
        Locacao salva = locacaoRepository.findAll().get(0);
        assertThat(salva.getStatus()).isEqualTo(LocacaoStatus.PENDENTE);
    }

    @Test
    void clientesDiferentesPodemCriarSolicitacoesPendentesSobrepostas() throws Exception {
        registrarCliente("cliente.a", "15151515151", "Cliente A", "a@exemplo.com");
        registrarCliente("cliente.b", "16161616161", "Cliente B", "b@exemplo.com");
        Integer clienteAId = usuarioRepository.findByLogin("cliente.a").orElseThrow().getCliente().getId();
        Integer clienteBId = usuarioRepository.findByLogin("cliente.b").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua AB, 13", "01013000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.a", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteAId, LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(3).toString(), null, null, null)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.b", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), clienteBId, LocalDate.now().plusDays(2).toString(), LocalDate.now().plusMonths(4).toString(), null, null, null)))
                .andExpect(status().isCreated());

        assertThat(locacaoRepository.count()).isEqualTo(2);
        assertThat(locacaoRepository.findAll()).allMatch(l -> l.getStatus() == LocacaoStatus.PENDENTE && Boolean.FALSE.equals(l.getAtivo()));
    }

    @Test
    void adminNaoPodeCriarLocacaoAtivaSobrepostaAOutraAtiva() throws Exception {
        Cliente cliente1 = salvarCliente("Cliente Ativo 1", "17171717171", "11917171717", "ativo1@exemplo.com");
        Cliente cliente2 = salvarCliente("Cliente Ativo 2", "18181818181", "11918181818", "ativo2@exemplo.com");
        Imovel imovel = salvarImovel("Rua Ativa, 14", "01014000", "1500.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente1.getId(), "2026-01-01", "2026-12-31", 10, "10.00", "1500.00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente2.getId(), "2026-06-01", "2027-01-31", 10, "10.00", "1500.00")))
                .andExpect(status().isUnprocessableContent());

        assertThat(locacaoRepository.count()).isEqualTo(1);
        Locacao salva = locacaoRepository.findAll().get(0);
        assertThat(salva.getStatus()).isEqualTo(LocacaoStatus.ATIVA);
        assertThat(salva.getAtivo()).isTrue();
    }

    private void registrarCliente(String login, String cpf, String nome, String email) throws Exception {
        String payload = """
                {
                  "login": "%s",
                  "senha": "senha123",
                  "cliente": {
                    "nomeCliente": "%s",
                    "cpf": "%s",
                    "telefone": "(11) 99999-8888",
                    "email": "%s",
                    "dtNascimento": "1990-05-10"
                  }
                }
                """.formatted(login, nome, cpf, email);

        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());
        entityManager.flush();
        entityManager.clear();
    }

    private Cliente salvarCliente(String nome, String cpf, String telefone, String email) {
        Cliente cliente = new Cliente();
        cliente.setNome(nome);
        cliente.setCpf(cpf);
        cliente.setTelefone(telefone);
        cliente.setEmail(email);
        cliente.setDtNascimento(LocalDate.of(1990, 1, 10));
        Cliente salvo = clienteRepository.save(cliente);
        entityManager.flush();
        return salvo;
    }

    private Imovel salvarImovel(String endereco, String cep, String valorAluguelSug) {
        Imovel imovel = new Imovel();
        imovel.setTipoImovel("Apartamento");
        imovel.setEndereco(endereco);
        imovel.setCep(cep);
        imovel.setDormitorios(2);
        imovel.setBanheiros(1);
        imovel.setSuites(1);
        imovel.setMetragem(70);
        imovel.setValorAluguelSug(new BigDecimal(valorAluguelSug));
        Imovel salvo = imovelRepository.save(imovel);
        entityManager.flush();
        return salvo;
    }

    private String locacaoPayload(Integer imovelId, Integer inquilinoId, String inicio, String fim,
                                  Integer diaVencimento, String percMulta, String valorAluguel) {
        String diaVencimentoJson = diaVencimento == null ? "null" : diaVencimento.toString();
        String percMultaJson = percMulta == null ? "null" : percMulta;
        String valorAluguelJson = valorAluguel == null ? "null" : valorAluguel;

        return """
                {
                  "imovelId": %d,
                  "inquilinoId": %d,
                  "dataInicio": "%s",
                  "dataFim": "%s",
                  "diaVencimento": %s,
                  "percMulta": %s,
                  "valorAluguel": %s,
                  "obs": "Teste"
                }
                """.formatted(imovelId, inquilinoId, inicio, fim, diaVencimentoJson, percMultaJson, valorAluguelJson);
    }

    private Integer extrairId(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString();
        String marker = "\"id\":";
        int start = content.indexOf(marker) + marker.length();
        int end = content.indexOf(',', start);
        if (end == -1) {
            end = content.indexOf('}', start);
        }
        return Integer.valueOf(content.substring(start, end).trim());
    }
}