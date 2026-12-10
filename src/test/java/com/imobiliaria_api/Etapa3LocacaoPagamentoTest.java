package com.imobiliaria_api;

import com.imobiliaria_api.entity.Aluguel;
import com.imobiliaria_api.entity.Cliente;
import com.imobiliaria_api.entity.Imovel;
import com.imobiliaria_api.entity.Locacao;
import com.imobiliaria_api.entity.LocacaoStatus;
import com.imobiliaria_api.repository.AluguelRepository;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class Etapa3LocacaoPagamentoTest {

    @Autowired private WebApplicationContext context;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private ImovelRepository imovelRepository;
    @Autowired private LocacaoRepository locacaoRepository;
    @Autowired private AluguelRepository aluguelRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private com.imobiliaria_api.service.LocacaoService locacaoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void aprovaSolicitacaoPendenteERevalidaConflito() throws Exception {
        registrarCliente("cli.aprova", "11111111111", "Cliente Aprova", "aprova@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cli.aprova").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua A, 1", "01001000", "1200.00");
        Locacao pendente = salvarLocacao(imovel, clienteRepository.findById(clienteId).orElseThrow(), LocacaoStatus.PENDENTE, false,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(2), 10, new BigDecimal("10.00"), new BigDecimal("1200.00"));
        salvarLocacao(imovel, salvarCliente("Outro", "22222222222", "outro@exemplo.com"), LocacaoStatus.ATIVA, true,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(1), 10, new BigDecimal("10.00"), new BigDecimal("1200.00"));

        mockMvc.perform(patch("/locacoes/{id}/aprovar", pendente.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());

        assertThat(locacaoRepository.findById(pendente.getId()).orElseThrow().getStatus()).isEqualTo(LocacaoStatus.PENDENTE);
    }

    @Test
    void aprovaSolicitacaoPendenteComSucesso() throws Exception {
        registrarCliente("cli.ok", "33333333333", "Cliente Ok", "ok@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cli.ok").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua B, 2", "01002000", "1300.00");
        Locacao pendente = salvarLocacao(imovel, clienteRepository.findById(clienteId).orElseThrow(), LocacaoStatus.PENDENTE, false,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(2), 10, new BigDecimal("10.00"), new BigDecimal("1300.00"));

        mockMvc.perform(patch("/locacoes/{id}/aprovar", pendente.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ATIVA"))
                .andExpect(jsonPath("$.ativo").value(true));

        Locacao salva = locacaoRepository.findById(pendente.getId()).orElseThrow();
        assertThat(salva.getStatus()).isEqualTo(LocacaoStatus.ATIVA);
        assertThat(salva.getAtivo()).isTrue();
    }

    @Test
    void encerraECancelaComTransicoesValidas() throws Exception {
        Imovel imovel = salvarImovel("Rua C, 3", "01003000", "1000.00");
        Cliente cliente = salvarCliente("Cliente C", "44444444444", "c@exemplo.com");
        Locacao ativa = salvarLocacao(imovel, cliente, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,1,1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));

        mockMvc.perform(patch("/locacoes/{id}/encerrar", ativa.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENCERRADA"))
                .andExpect(jsonPath("$.ativo").value(false));

        Locacao encerrada = locacaoRepository.findById(ativa.getId()).orElseThrow();
        assertThat(encerrada.getStatus()).isEqualTo(LocacaoStatus.ENCERRADA);
        assertThat(encerrada.getAtivo()).isFalse();

        mockMvc.perform(patch("/locacoes/{id}/cancelar", ativa.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cancelaPendente() throws Exception {
        Imovel imovel = salvarImovel("Rua D, 4", "01004000", "1000.00");
        Cliente cliente = salvarCliente("Cliente D", "55555555555", "d@exemplo.com");
        Locacao pendente = salvarLocacao(imovel, cliente, LocacaoStatus.PENDENTE, false,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));

        mockMvc.perform(patch("/locacoes/{id}/cancelar", pendente.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"))
                .andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    void naoPermitePagamentoParaLocacaoNaoAtiva() throws Exception {
        Imovel imovel = salvarImovel("Rua E, 5", "01005000", "1000.00");
        Cliente cliente = salvarCliente("Cliente E", "66666666666", "e@exemplo.com");
        Locacao pendente = salvarLocacao(imovel, cliente, LocacaoStatus.PENDENTE, false,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));

        mockMvc.perform(post("/alugueis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(pendente.getId(), "2026-12-10", "1000.00", "x")))
                .andExpect(status().isUnprocessableEntity());

        assertThat(aluguelRepository.count()).isZero();
    }

    @Test
    void criaPagamentoParaLocacaoAtivaEImpedeTransferenciaEExclusao() throws Exception {
        Imovel imovel = salvarImovel("Rua F, 6", "01006000", "1000.00");
        Cliente cliente = salvarCliente("Cliente F", "77777777777", "f@exemplo.com");
        Locacao ativa = salvarLocacao(imovel, cliente, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));
        Locacao outra = salvarLocacao(imovel, salvarCliente("Cliente G", "88888888888", "g@exemplo.com"), LocacaoStatus.ATIVA, true,
                LocalDate.of(2027,1,1), LocalDate.of(2028,1,1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));

        mockMvc.perform(post("/alugueis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(ativa.getId(), "2026-12-10", "1000.00", "ok")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.locacaoId").value(ativa.getId()))
                .andExpect(jsonPath("$.valorPago").value(1000.00));

        Aluguel pagamento = aluguelRepository.findAll().get(0);

        mockMvc.perform(put("/alugueis/{id}", pagamento.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(outra.getId(), "2026-12-10", "1000.00", "tentativa")))
                .andExpect(status().isUnprocessableEntity());

        // valor e vencimento imutáveis
        mockMvc.perform(put("/alugueis/{id}", pagamento.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(ativa.getId(), "2026-12-11", "1000.00", "muda venc")))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(put("/alugueis/{id}", pagamento.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(ativa.getId(), "2026-12-10", "999.99", "muda valor")))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(put("/alugueis/{id}", pagamento.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(ativa.getId(), "2026-12-10", "1000.00", "obs nova")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obs").value("obs nova"))
                .andExpect(jsonPath("$.valorPago").value(1000.00));

        Aluguel atualizado = aluguelRepository.findById(pagamento.getId()).orElseThrow();
        assertThat(atualizado.getObs()).isEqualTo("obs nova");
        assertThat(atualizado.getValorPago()).isEqualByComparingTo("1000.00");
        assertThat(atualizado.getDtVencimento()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(atualizado.getLocacao().getId()).isEqualTo(ativa.getId());

        // ADMIN autenticado, mas exclusão física proibida por regra de negócio
        mockMvc.perform(delete("/alugueis/{id}", pagamento.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());
        assertThat(aluguelRepository.existsById(pagamento.getId())).isTrue();
    }

    @Test
    void locacaoComPagamentoNaoPodeTerContratoAlteradoNemSerExcluida() throws Exception {
        Imovel imovel = salvarImovel("Rua H, 8", "01008000", "1000.00");
        Imovel imovel2 = salvarImovel("Rua H2, 9", "01009000", "1100.00");
        Cliente cliente = salvarCliente("Cliente H", "99999999999", "h@exemplo.com");
        Locacao ativa = salvarLocacao(imovel, cliente, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));
        salvarAluguel(ativa, LocalDate.of(2026,5,10), new BigDecimal("1000.00"), "pg");

        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel2.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "10", "10.00", "1000.00", "muda contrato")))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "10", "10.00", "1000.00", "somente obs")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obs").value("somente obs"));

        Locacao apos = locacaoRepository.findById(ativa.getId()).orElseThrow();
        assertThat(apos.getObs()).isEqualTo("somente obs");
        assertThat(apos.getImovel().getId()).isEqualTo(imovel.getId());
        assertThat(apos.getValorAluguel()).isEqualByComparingTo("1000.00");

        mockMvc.perform(delete("/locacoes/{id}", ativa.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());
        assertThat(locacaoRepository.existsById(ativa.getId())).isTrue();
        assertThat(aluguelRepository.count()).isEqualTo(1);
    }

    @Test
    void transicoesInvalidasEEstadosFinaisNaoReativam() throws Exception {
        Imovel imovel = salvarImovel("Rua T, 1", "01011000", "1000.00");
        Cliente cliente = salvarCliente("Cliente T", "12121212121", "t@exemplo.com");
        Locacao pendente = salvarLocacao(imovel, cliente, LocacaoStatus.PENDENTE, false,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));

        // PENDENTE não pode encerrar
        mockMvc.perform(patch("/locacoes/{id}/encerrar", pendente.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());

        // aprova -> ATIVA
        mockMvc.perform(patch("/locacoes/{id}/aprovar", pendente.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ATIVA"))
                .andExpect(jsonPath("$.ativo").value(true));

        // ATIVA não pode aprovar novamente como transição pendente->ativa (já ativa)
        mockMvc.perform(patch("/locacoes/{id}/aprovar", pendente.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());

        // encerra -> ENCERRADA
        mockMvc.perform(patch("/locacoes/{id}/encerrar", pendente.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENCERRADA"))
                .andExpect(jsonPath("$.ativo").value(false));

        // estado final não reativa
        mockMvc.perform(patch("/locacoes/{id}/ativacao", pendente.getId()).param("ativo", "true")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());

        Locacao finalLoc = locacaoRepository.findById(pendente.getId()).orElseThrow();
        assertThat(finalLoc.getStatus()).isEqualTo(LocacaoStatus.ENCERRADA);
        assertThat(finalLoc.getAtivo()).isFalse();
    }

    @Test
    void endpointLegadoAtivacaoRespeitaTransicoesESincroniza() throws Exception {
        Imovel imovel = salvarImovel("Rua L, 1", "01012000", "1000.00");
        Cliente cliente = salvarCliente("Cliente L", "13131313131", "l@exemplo.com");
        Locacao pendente = salvarLocacao(imovel, cliente, LocacaoStatus.PENDENTE, false,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));

        // ativo=true em pendente => aprova
        mockMvc.perform(patch("/locacoes/{id}/ativacao", pendente.getId()).param("ativo", "true")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ATIVA"))
                .andExpect(jsonPath("$.ativo").value(true));

        // ativo=false em ativa => encerra
        mockMvc.perform(patch("/locacoes/{id}/ativacao", pendente.getId()).param("ativo", "false")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENCERRADA"))
                .andExpect(jsonPath("$.ativo").value(false));

        // registro legado sem status recebe tratamento seguro (sincroniza)
        Locacao legado = salvarLocacao(imovel, salvarCliente("Cliente Legacy", "14141414141", "leg@exemplo.com"),
                null, false, LocalDate.of(2020,1,1), LocalDate.of(2020,6,1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));
        mockMvc.perform(patch("/locacoes/{id}/ativacao", legado.getId()).param("ativo", "true")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());
        Locacao legadoApos = locacaoRepository.findById(legado.getId()).orElseThrow();
        assertThat(legadoApos.getStatus()).isEqualTo(LocacaoStatus.INATIVA_LEGADA);
        assertThat(legadoApos.getAtivo()).isFalse();
    }

    @Test
    void permissoesPagamentoEDeleteProibidoMesmoAdmin() throws Exception {
        registrarCliente("cli.pag", "15151515151", "Cliente P", "p@exemplo.com");
        Integer clienteId = usuarioRepository.findByLogin("cli.pag").orElseThrow().getCliente().getId();
        Imovel imovel = salvarImovel("Rua P, 1", "01013000", "1000.00");
        Locacao ativa = salvarLocacao(imovel, clienteRepository.findById(clienteId).orElseThrow(), LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));
        Aluguel pagamento = salvarAluguel(ativa, LocalDate.of(2026,5,10), new BigDecimal("1000.00"), "pg");

        // CLIENTE não cria/atualiza/exclui pagamento
        mockMvc.perform(post("/alugueis")
                        .with(httpBasic("cli.pag", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(ativa.getId(), "2026-06-10", "1000.00", "ok")))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/alugueis/{id}", pagamento.getId())
                        .with(httpBasic("cli.pag", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(ativa.getId(), "2026-05-10", "1000.00", "x")))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/alugueis/{id}", pagamento.getId()).with(httpBasic("cli.pag", "senha123")))
                .andExpect(status().isForbidden());

        // ADMIN autenticado, mas exclusão física proibida por regra de negócio/histórico
        mockMvc.perform(delete("/alugueis/{id}", pagamento.getId()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(delete("/alugueis/{id}", pagamento.getId()))
                .andExpect(status().isUnauthorized());

        Aluguel apos = aluguelRepository.findById(pagamento.getId()).orElseThrow();
        assertThat(apos.getValorPago()).isEqualByComparingTo("1000.00");
        assertThat(apos.getDtVencimento()).isEqualTo(LocalDate.of(2026,5,10));
        assertThat(apos.getLocacao().getId()).isEqualTo(ativa.getId());
    }

    private void registrarCliente(String login, String cpf, String nome, String email) throws Exception {
        String payload = """
                {
                  "login": "%s",
                  "senha": "senha123",
                  "cliente": {
                    "nomeCliente": "%s",
                    "cpf": "%s",
                    "telefone": "11999990000",
                    "email": "%s",
                    "dtNascimento": "1990-01-01"
                  }
                }
                """.formatted(login, nome, cpf, email);
        mockMvc.perform(post("/auth/registro").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated());
        entityManager.flush();
        entityManager.clear();
    }

    private Cliente salvarCliente(String nome, String cpf, String email) {
        Cliente c = new Cliente();
        c.setNome(nome); c.setCpf(cpf); c.setTelefone("11999990000"); c.setEmail(email); c.setDtNascimento(LocalDate.of(1990,1,1));
        return clienteRepository.saveAndFlush(c);
    }

    private Imovel salvarImovel(String endereco, String cep, String valor) {
        Imovel i = new Imovel();
        i.setTipoImovel("Apartamento"); i.setEndereco(endereco); i.setCep(cep);
        i.setDormitorios(2); i.setBanheiros(1); i.setSuites(1); i.setMetragem(60);
        i.setValorAluguelSug(new BigDecimal(valor)); i.setObs("teste");
        return imovelRepository.saveAndFlush(i);
    }

    private Locacao salvarLocacao(Imovel imovel, Cliente cliente, LocacaoStatus status, boolean ativo,
                                  LocalDate inicio, LocalDate fim, Integer venc, BigDecimal multa, BigDecimal valor) {
        Locacao l = new Locacao();
        l.setImovel(imovel); l.setCliente(cliente); l.setStatus(status); l.setAtivo(ativo);
        l.setDataInicio(inicio); l.setDataFim(fim); l.setDataVencimento(venc); l.setPercMulta(multa); l.setValorAluguel(valor); l.setObs("seed");
        return locacaoRepository.saveAndFlush(l);
    }

    private Aluguel salvarAluguel(Locacao locacao, LocalDate venc, BigDecimal valor, String obs) {
        Aluguel a = new Aluguel();
        a.setLocacao(locacao); a.setDtVencimento(venc); a.setValorPago(valor); a.setObs(obs);
        return aluguelRepository.saveAndFlush(a);
    }

    private String aluguelPayload(Integer locacaoId, String dt, String valor, String obs) {
        return """
                {"locacaoId": %d, "dtVencimento": "%s", "valorPago": %s, "obs": "%s"}
                """.formatted(locacaoId, dt, valor, obs);
    }

    private String locacaoPayload(Integer imovelId, Integer inquilinoId, String inicio, String fim,
                                  String dia, String multa, String valor, String obs) {
        return """
                {
                  "imovelId": %d,
                  "inquilinoId": %d,
                  "dataInicio": "%s",
                  "dataFim": "%s",
                  "diaVencimento": %s,
                  "percMulta": %s,
                  "valorAluguel": %s,
                  "obs": "%s"
                }
                """.formatted(imovelId, inquilinoId, inicio, fim, dia, multa, valor, obs);
    }

    private String locacaoPayloadSomenteObs(Integer imovelId, Integer clienteId, String inicio, String fim, String obs) {
        return """
                {
                  "imovelId": %d,
                  "inquilinoId": %d,
                  "dataInicio": "%s",
                  "dataFim": "%s",
                  "obs": "%s"
                }
                """.formatted(imovelId, clienteId, inicio, fim, obs);
    }

    @Test
    void atualizacaoLocacaoComPagamento_permiteSomenteObsQuandoOpcionaisOmitidos() throws Exception {
        Imovel imovel = salvarImovel("Rua O1, 1", "01014000", "1500.00");
        Cliente cliente = salvarCliente("Cliente O1", "16161616161", "o1@exemplo.com");
        Locacao ativa = salvarLocacao(imovel, cliente, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 10, new BigDecimal("10.00"), new BigDecimal("1500.00"));
        salvarAluguel(ativa, LocalDate.of(2026,5,10), new BigDecimal("1500.00"), "pg");

        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayloadSomenteObs(imovel.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "obs apenas")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obs").value("obs apenas"))
                .andExpect(jsonPath("$.valorAluguel").value(1500.00))
                .andExpect(jsonPath("$.diaVencimento").value(10))
                .andExpect(jsonPath("$.percMulta").value(10.00));

        Locacao apos = locacaoRepository.findById(ativa.getId()).orElseThrow();
        assertThat(apos.getObs()).isEqualTo("obs apenas");
        assertThat(apos.getValorAluguel()).isEqualByComparingTo("1500.00");
        assertThat(apos.getPercMulta()).isEqualByComparingTo("10.00");
        assertThat(apos.getDataVencimento()).isEqualTo(10);
    }

    @Test
    void atualizacaoLocacaoComPagamento_rejeitaMudancaDeOpcionaisMesmoSeEnviados() throws Exception {
        Imovel imovel = salvarImovel("Rua O2, 1", "01015000", "1500.00");
        Cliente cliente = salvarCliente("Cliente O2", "17171717171", "o2@exemplo.com");
        Locacao ativa = salvarLocacao(imovel, cliente, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 10, new BigDecimal("10.00"), new BigDecimal("1500.00"));
        salvarAluguel(ativa, LocalDate.of(2026,5,10), new BigDecimal("1500.00"), "pg");

        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "10", "10.00", "1501.00", "x")))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "10", "11.00", "1500.00", "x")))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "11", "10.00", "1500.00", "x")))
                .andExpect(status().isUnprocessableEntity());

        Locacao apos = locacaoRepository.findById(ativa.getId()).orElseThrow();
        assertThat(apos.getValorAluguel()).isEqualByComparingTo("1500.00");
        assertThat(apos.getPercMulta()).isEqualByComparingTo("10.00");
        assertThat(apos.getDataVencimento()).isEqualTo(10);
    }

    @Test
    void atualizacaoLocacaoSemPagamento_preservaValoresNegociadosQuandoOpcionaisOmitidos() throws Exception {
        Imovel imovel = salvarImovel("Rua O3, 1", "01016000", "2000.00");
        Cliente cliente = salvarCliente("Cliente O3", "18181818181", "o3@exemplo.com");
        Locacao ativa = salvarLocacao(imovel, cliente, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 15, new BigDecimal("5.50"), new BigDecimal("1700.00"));

        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayloadSomenteObs(imovel.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "mantem contrato")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obs").value("mantem contrato"))
                .andExpect(jsonPath("$.valorAluguel").value(1700.00))
                .andExpect(jsonPath("$.percMulta").value(5.50))
                .andExpect(jsonPath("$.diaVencimento").value(15));

        Locacao apos = locacaoRepository.findById(ativa.getId()).orElseThrow();
        assertThat(apos.getValorAluguel()).isEqualByComparingTo("1700.00");
        assertThat(apos.getPercMulta()).isEqualByComparingTo("5.50");
        assertThat(apos.getDataVencimento()).isEqualTo(15);
    }

    @Test
    void atualizacaoLocacaoSemPagamento_atualizaOpcionaisQuandoEnviadosEValidaConflitoAoTrocarImovel() throws Exception {
        Imovel imovel1 = salvarImovel("Rua O4, 1", "01017000", "2000.00");
        Imovel imovel2 = salvarImovel("Rua O4, 2", "01018000", "2200.00");
        Cliente cliente = salvarCliente("Cliente O4", "19191919191", "o4@exemplo.com");
        Locacao ativa = salvarLocacao(imovel1, cliente, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 10, new BigDecimal("10.00"), new BigDecimal("1700.00"));

        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel1.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "12", "8.00", "1800.00", "upd")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diaVencimento").value(12))
                .andExpect(jsonPath("$.percMulta").value(8.00))
                .andExpect(jsonPath("$.valorAluguel").value(1800.00));

        Cliente outro = salvarCliente("Cliente O4b", "20202020202", "o4b@exemplo.com");
        salvarLocacao(imovel2, outro, LocacaoStatus.ATIVA, true,
                LocalDate.of(2024,1,1), LocalDate.of(2026,12,31), 10, new BigDecimal("10.00"), new BigDecimal("2200.00"));

        mockMvc.perform(put("/locacoes/{id}", ativa.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel2.getId(), cliente.getId(), "2024-01-01", "2026-12-31", "12", "8.00", "1800.00", "troca")))
                .andExpect(status().isUnprocessableEntity());

        Locacao apos = locacaoRepository.findById(ativa.getId()).orElseThrow();
        assertThat(apos.getImovel().getId()).isEqualTo(imovel1.getId());
        assertThat(apos.getValorAluguel()).isEqualByComparingTo("1800.00");
    }

    @Test
    void alterarAtivacaoValidaStaffNoService() {
        Imovel imovel = salvarImovel("Rua O5, 1", "01019000", "1000.00");
        Cliente cliente = salvarCliente("Cliente O5", "21212121212", "o5@exemplo.com");
        Locacao pendente = salvarLocacao(imovel, cliente, LocacaoStatus.PENDENTE, false,
                LocalDate.now().plusDays(1), LocalDate.now().plusMonths(1), 10, new BigDecimal("10.00"), new BigDecimal("1000.00"));

        org.springframework.security.authentication.UsernamePasswordAuthenticationToken auth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "cliente-sem-staff", "x", java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CLIENTE")));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            assertThatThrownBy(() -> locacaoService.alterarAtivacao(pendente.getId(), true))
                    .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }

        Locacao apos = locacaoRepository.findById(pendente.getId()).orElseThrow();
        assertThat(apos.getStatus()).isEqualTo(LocacaoStatus.PENDENTE);
        assertThat(apos.getAtivo()).isFalse();
    }
}
