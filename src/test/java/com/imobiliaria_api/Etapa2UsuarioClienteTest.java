package com.imobiliaria_api;

import com.imobiliaria_api.entity.Cliente;
import com.imobiliaria_api.entity.Imovel;
import com.imobiliaria_api.entity.Perfil;
import com.imobiliaria_api.entity.PerfilNome;
import com.imobiliaria_api.entity.Usuario;
import com.imobiliaria_api.repository.AluguelRepository;
import com.imobiliaria_api.repository.ClienteRepository;
import com.imobiliaria_api.repository.ImovelRepository;
import com.imobiliaria_api.repository.LocacaoRepository;
import com.imobiliaria_api.repository.PerfilRepository;
import com.imobiliaria_api.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class Etapa2UsuarioClienteTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private ImovelRepository imovelRepository;

    @Autowired
    private LocacaoRepository locacaoRepository;

    @Autowired
    private AluguelRepository aluguelRepository;

    @Autowired
    private PerfilRepository perfilRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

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
    void deveRegistrarUsuarioClienteCriandoClienteEVinculoNaMesmaTransacao() throws Exception {
        Cliente clienteTerceiro = salvarCliente("Outro Cliente", "99988877766", "11911112222", "outro@exemplo.com");

        String payload = """
                {
                  "login": "novo.cliente",
                  "senha": "senha123",
                  "clienteId": %d,
                  "cliente": {
                    "nomeCliente": "Maria Oliveira",
                    "cpf": "12345678909",
                    "telefone": "(11) 99999-8888",
                    "email": "maria@exemplo.com",
                    "dtNascimento": "1992-04-15"
                  }
                }
                """.formatted(clienteTerceiro.getId());

        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.login").value("novo.cliente"))
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.perfis[0]").value("CLIENTE"))
                .andExpect(jsonPath("$.clienteId").isNumber());

        entityManager.flush();
        entityManager.clear();

        Usuario usuarioSalvo = usuarioRepository.findByLogin("novo.cliente").orElseThrow();
        assertThat(usuarioSalvo.getCliente()).isNotNull();
        assertThat(usuarioSalvo.getCliente().getId()).isNotEqualTo(clienteTerceiro.getId());
        assertThat(usuarioSalvo.getCliente().getCpf()).isEqualTo("12345678909");
        assertThat(usuarioSalvo.getCliente().getTelefone()).isEqualTo("11999998888");
        assertThat(usuarioRepository.existsByClienteId(clienteTerceiro.getId())).isFalse();

        mockMvc.perform(get("/auth/me")
                        .with(httpBasic("novo.cliente", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("novo.cliente"))
                .andExpect(jsonPath("$.clienteId").value(usuarioSalvo.getCliente().getId()));

        mockMvc.perform(get("/auth/me/cliente")
                        .with(httpBasic("novo.cliente", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(usuarioSalvo.getCliente().getId()))
                .andExpect(jsonPath("$.cpf").value("12345678909"))
                .andExpect(jsonPath("$.telefone").value("(11) 99999-8888"));
    }

    @Test
    void deveRejeitarRegistroSemDadosDeClienteOuComDadosInvalidosSemGerarOrfaos() throws Exception {
        String semCliente = """
                {
                  "login": "sem.cliente",
                  "senha": "senha123"
                }
                """;

        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(semCliente))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[0].campo").value("cliente"));

        String clienteInvalido = registroPayload("cliente.invalido", "senha123", "Joao", "123", "11", "email-invalido");

        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clienteInvalido))
                .andExpect(status().isBadRequest());

        entityManager.flush();
        entityManager.clear();

        assertThat(usuarioRepository.findByLogin("sem.cliente")).isEmpty();
        assertThat(usuarioRepository.findByLogin("cliente.invalido")).isEmpty();
        assertThat(clienteRepository.count()).isZero();
    }

    @Test
    void deveRejeitarRegistroComCpfJaCadastradoELoginDuplicadoComRollback() throws Exception {
        Cliente existente = salvarCliente("Cliente Existente", "12345678909", "11988887777", "existente@exemplo.com");

        String cpfDuplicado = registroPayload("atacante", "senha123", "Atacante", "12345678909", "(11) 97777-6666", "atacante@exemplo.com");

        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cpfDuplicado))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("Já existe um cliente cadastrado com este CPF"));

        entityManager.flush();
        entityManager.clear();

        assertThat(usuarioRepository.findByLogin("atacante")).isEmpty();
        assertThat(usuarioRepository.existsByClienteId(existente.getId())).isFalse();
        assertThat(clienteRepository.count()).isEqualTo(1);

        String loginDuplicado = registroPayload("admin", "senha123", "Outro Nome", "98765432100", "(11) 96666-5555", "outro@exemplo.com");

        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginDuplicado))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("Já existe um usuário cadastrado com este login"));

        entityManager.flush();
        entityManager.clear();

        assertThat(clienteRepository.existsByCpf("98765432100")).isFalse();
        assertThat(clienteRepository.count()).isEqualTo(1);
    }

    @Test
    void devePermitirAcessoAsPropriasLocacoesEPagamentosEBloquearDadosDeTerceiros() throws Exception {
        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registroPayload("cliente.um", "senha123", "Cliente Um", "11122233344", "(11) 91111-1111", "um@exemplo.com")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registroPayload("cliente.dois", "senha123", "Cliente Dois", "55566677788", "(11) 92222-2222", "dois@exemplo.com")))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();

        Integer clienteUmId = usuarioRepository.findByLogin("cliente.um").orElseThrow().getCliente().getId();
        Integer clienteDoisId = usuarioRepository.findByLogin("cliente.dois").orElseThrow().getCliente().getId();

        Imovel imovel1 = salvarImovel("Rua A, 100", "01310100", "2500.00");
        Imovel imovel2 = salvarImovel("Rua B, 200", "20040020", "3200.00");

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.um", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel1.getId(), clienteUmId, LocalDate.now().toString(), LocalDate.now().plusMonths(6).toString(), 10, "10.00", "2500.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inquilino.id").value(clienteUmId))
                .andExpect(jsonPath("$.ativo").value(false));

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel2.getId(), clienteDoisId, "2026-02-01", "2026-11-30", 10, "2.50", "1000.00")))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();

        Integer locacaoUmId = locacaoRepository.findAll().stream()
                .filter(l -> clienteUmId.equals(l.getCliente().getId()))
                .findFirst()
                .orElseThrow()
                .getId();
        Integer locacaoDoisId = locacaoRepository.findAll().stream()
                .filter(l -> clienteDoisId.equals(l.getCliente().getId()))
                .findFirst()
                .orElseThrow()
                .getId();

        mockMvc.perform(patch("/locacoes/{id}/aprovar", locacaoUmId)
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ATIVA"))
                .andExpect(jsonPath("$.ativo").value(true));

        mockMvc.perform(post("/alugueis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(locacaoUmId, "2026-02-10", "2500.00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/alugueis")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aluguelPayload(locacaoDoisId, "2026-03-10", "3200.00")))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();

        Integer aluguelUmId = aluguelRepository.findAll().stream()
                .filter(a -> locacaoUmId.equals(a.getLocacao().getId()))
                .findFirst()
                .orElseThrow()
                .getId();
        Integer aluguelDoisId = aluguelRepository.findAll().stream()
                .filter(a -> locacaoDoisId.equals(a.getLocacao().getId()))
                .findFirst()
                .orElseThrow()
                .getId();

        mockMvc.perform(get("/locacoes")
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].id").value(locacaoUmId));

        mockMvc.perform(get("/locacoes/{id}", locacaoUmId)
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(locacaoUmId));

        mockMvc.perform(get("/alugueis")
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].id").value(aluguelUmId));

        mockMvc.perform(get("/alugueis/{id}", aluguelUmId)
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(aluguelUmId));

        mockMvc.perform(get("/locacoes/{id}", locacaoDoisId)
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/alugueis/{id}", aluguelDoisId)
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/locacoes")
                        .with(httpBasic("cliente.um", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locacaoPayload(imovel2.getId(), clienteDoisId, LocalDate.now().plusDays(1).toString(), LocalDate.now().plusMonths(6).toString(), 10, "10.00", "3200.00")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/clientes")
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/clientes/{id}", clienteDoisId)
                        .with(httpBasic("cliente.um", "senha123")))
                .andExpect(status().isForbidden());
    }

    @Test
    void devePermitirVinculoSelfServiceParaUsuarioLegadoSemVinculoEBloquearAlteracaoPosterior() throws Exception {
        salvarUsuarioLegadoSemCliente("legado.cliente", "senha123");
        Cliente clienteTerceiro = salvarCliente("Terceiro", "44455566677", "11944443333", "terceiro@exemplo.com");

        mockMvc.perform(get("/auth/me")
                        .with(httpBasic("legado.cliente", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("legado.cliente"))
                .andExpect(jsonPath("$.clienteId").isEmpty());

        mockMvc.perform(get("/auth/me/cliente")
                        .with(httpBasic("legado.cliente", "senha123")))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/locacoes")
                        .with(httpBasic("legado.cliente", "senha123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/auth/me/cliente")
                        .with(httpBasic("legado.cliente", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clientePayload("Tentativa Terceiro", "44455566677", "(11) 93333-2222", "invasor@exemplo.com")))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("Já existe um cliente cadastrado com este CPF"));

        entityManager.flush();
        entityManager.clear();

        assertThat(usuarioRepository.findByLogin("legado.cliente").orElseThrow().getCliente()).isNull();
        assertThat(usuarioRepository.existsByClienteId(clienteTerceiro.getId())).isFalse();

        mockMvc.perform(post("/auth/me/cliente")
                        .with(httpBasic("legado.cliente", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clientePayload("Legado Silva", "33344455566", "(21) 98888-7777", "legado@exemplo.com")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cpf").value("33344455566"))
                .andExpect(jsonPath("$.telefone").value("(21) 98888-7777"));

        entityManager.flush();
        entityManager.clear();

        Usuario usuarioVinculado = usuarioRepository.findByLogin("legado.cliente").orElseThrow();
        assertThat(usuarioVinculado.getCliente()).isNotNull();
        Integer clienteVinculadoId = usuarioVinculado.getCliente().getId();
        assertThat(usuarioVinculado.getCliente().getTelefone()).isEqualTo("21988887777");

        mockMvc.perform(get("/auth/me/cliente")
                        .with(httpBasic("legado.cliente", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(clienteVinculadoId))
                .andExpect(jsonPath("$.telefone").value("(21) 98888-7777"));

        mockMvc.perform(get("/locacoes")
                        .with(httpBasic("legado.cliente", "senha123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(0));

        mockMvc.perform(post("/auth/me/cliente")
                        .with(httpBasic("legado.cliente", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clientePayload("Outro Nome", "77788899900", "(11) 95555-4444", "novo@exemplo.com")))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("Este usuário já possui um cliente vinculado"));

        mockMvc.perform(put("/auth/me/cliente")
                        .with(httpBasic("legado.cliente", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clientePayload("Outro Nome", "77788899900", "(11) 95555-4444", "novo@exemplo.com")))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(delete("/auth/me/cliente")
                        .with(httpBasic("legado.cliente", "senha123")))
                .andExpect(status().isMethodNotAllowed());

        entityManager.flush();
        entityManager.clear();

        assertThat(usuarioRepository.findByLogin("legado.cliente").orElseThrow().getCliente().getId())
                .isEqualTo(clienteVinculadoId);
    }

    @Test
    void deveBloquearAcessoAosEndpointsSelfServicePorAdminEAtendente() throws Exception {
        salvarUsuarioStaff("atendente.teste", "senha123", PerfilNome.ATENDENTE);

        String clienteJson = clientePayload("Qualquer", "22233344455", "(11) 91234-5678", "q@exemplo.com");

        mockMvc.perform(get("/auth/me/cliente")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/auth/me/cliente")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clienteJson))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/auth/me/cliente")
                        .with(httpBasic("atendente.teste", "senha123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/auth/me/cliente")
                        .with(httpBasic("atendente.teste", "senha123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clienteJson))
                .andExpect(status().isForbidden());
    }

    @Test
    void devePreservarRegrasAdministrativasDeUsuarios() throws Exception {
        Cliente cliente1 = salvarCliente("Cliente Um", "10101010101", "11910101010", "c1@exemplo.com");
        Cliente cliente2 = salvarCliente("Cliente Dois", "20202020202", "11920202020", "c2@exemplo.com");

        String clienteSemId = """
                {
                  "login": "adm.sem.cli",
                  "senha": "senha123",
                  "ativo": true,
                  "perfis": ["CLIENTE"]
                }
                """;

        mockMvc.perform(post("/usuarios")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clienteSemId))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("Usuário CLIENTE deve estar vinculado a um cliente"));

        String perfisMisturados = """
                {
                  "login": "adm.misturado",
                  "senha": "senha123",
                  "ativo": true,
                  "perfis": ["ADMIN", "CLIENTE"],
                  "clienteId": %d
                }
                """.formatted(cliente1.getId());

        mockMvc.perform(post("/usuarios")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(perfisMisturados))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("O perfil CLIENTE não pode ser combinado com perfis administrativos"));

        String usuarioClienteValido = """
                {
                  "login": "adm.criado.cli1",
                  "senha": "senha123",
                  "ativo": true,
                  "perfis": ["CLIENTE"],
                  "clienteId": %d
                }
                """.formatted(cliente1.getId());

        mockMvc.perform(post("/usuarios")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(usuarioClienteValido))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clienteId").value(cliente1.getId()));

        String clienteJaVinculado = """
                {
                  "login": "adm.criado.duplicado",
                  "senha": "senha123",
                  "ativo": true,
                  "perfis": ["CLIENTE"],
                  "clienteId": %d
                }
                """.formatted(cliente1.getId());

        mockMvc.perform(post("/usuarios")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clienteJaVinculado))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("Este cliente já possui um usuário vinculado"));

        String segundoUsuarioValido = """
                {
                  "login": "adm.criado.cli2",
                  "senha": "senha123",
                  "ativo": true,
                  "perfis": ["CLIENTE"],
                  "clienteId": %d
                }
                """.formatted(cliente2.getId());

        mockMvc.perform(post("/usuarios")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(segundoUsuarioValido))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();

        Integer segundoUsuarioId = usuarioRepository.findByLogin("adm.criado.cli2").orElseThrow().getId();

        String updateTentandoRoubarVinculo = """
                {
                  "login": "adm.criado.cli2",
                  "ativo": true,
                  "perfis": ["CLIENTE"],
                  "clienteId": %d
                }
                """.formatted(cliente1.getId());

        mockMvc.perform(put("/usuarios/{id}", segundoUsuarioId)
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateTentandoRoubarVinculo))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.titulo").value("Este cliente já possui um usuário vinculado"));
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

    private void salvarUsuarioLegadoSemCliente(String login, String senha) {
        Perfil perfilCliente = perfilRepository.findByNome(PerfilNome.CLIENTE).orElseThrow();
        Usuario usuario = new Usuario();
        usuario.setLogin(login);
        usuario.setSenha(passwordEncoder.encode(senha));
        usuario.setAtivo(true);
        usuario.setCliente(null);
        usuario.setPerfis(new HashSet<>(Set.of(perfilCliente)));
        usuarioRepository.save(usuario);
        entityManager.flush();
        entityManager.clear();
    }

    private void salvarUsuarioStaff(String login, String senha, PerfilNome perfilNome) {
        Perfil perfil = perfilRepository.findByNome(perfilNome).orElseThrow();
        Usuario usuario = new Usuario();
        usuario.setLogin(login);
        usuario.setSenha(passwordEncoder.encode(senha));
        usuario.setAtivo(true);
        usuario.setCliente(null);
        usuario.setPerfis(new HashSet<>(Set.of(perfil)));
        usuarioRepository.save(usuario);
        entityManager.flush();
        entityManager.clear();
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

    private String registroPayload(String login, String senha, String nome, String cpf, String telefone, String email) {
        return """
                {
                  "login": "%s",
                  "senha": "%s",
                  "cliente": %s
                }
                """.formatted(login, senha, clientePayload(nome, cpf, telefone, email));
    }

    private String locacaoPayload(Integer imovelId, Integer inquilinoId, String inicio, String fim,
                                  Integer diaVencimento, String percMulta, String valorAluguel) {
        return """
                {
                  "imovelId": %d,
                  "inquilinoId": %d,
                  "dataInicio": "%s",
                  "dataFim": "%s",
                  "diaVencimento": %d,
                  "percMulta": %s,
                  "valorAluguel": %s,
                  "obs": "Teste"
                }
                """.formatted(imovelId, inquilinoId, inicio, fim, diaVencimento, percMulta, valorAluguel);
    }

    private String aluguelPayload(Integer locacaoId, String dtVencimento, String valorPago) {
        return """
                {
                  "locacaoId": %d,
                  "dtVencimento": "%s",
                  "valorPago": %s,
                  "obs": "Pago"
                }
                """.formatted(locacaoId, dtVencimento, valorPago);
    }
}
