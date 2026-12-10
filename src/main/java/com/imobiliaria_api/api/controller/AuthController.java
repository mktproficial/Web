package com.imobiliaria_api.api.controller;

import com.imobiliaria_api.api.dto.input.ClienteRequest;
import com.imobiliaria_api.api.dto.input.RegistroRequest;
import com.imobiliaria_api.api.dto.output.ClienteResponse;
import com.imobiliaria_api.api.dto.output.UsuarioResponse;
import com.imobiliaria_api.api.mapper.ClienteMapper;
import com.imobiliaria_api.api.mapper.UsuarioMapper;
import com.imobiliaria_api.entity.Cliente;
import com.imobiliaria_api.entity.Usuario;
import com.imobiliaria_api.security.AutorizacaoService;
import com.imobiliaria_api.service.UsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/auth")
@Tag(name = "Autenticação", description = "Registro público, dados do usuário autenticado e autoatendimento de vínculo de cliente")
public class AuthController {

    private final UsuarioService service;
    private final UsuarioMapper mapper;
    private final ClienteMapper clienteMapper;
    private final AutorizacaoService autorizacaoService;

    public AuthController(UsuarioService service,
                          UsuarioMapper mapper,
                          ClienteMapper clienteMapper,
                          AutorizacaoService autorizacaoService) {
        this.service = service;
        this.mapper = mapper;
        this.clienteMapper = clienteMapper;
        this.autorizacaoService = autorizacaoService;
    }

    @PostMapping("/registro")
    @Operation(summary = "Registra um novo usuário CLIENTE com seu respectivo cadastro de cliente",
            description = "Endpoint público que cria atomicamente um novo Cliente e um novo Usuario com perfil CLIENTE. Não permite informar clienteId nem associar-se a um CPF já cadastrado.")
    public ResponseEntity<UsuarioResponse> registro(@Valid @RequestBody RegistroRequest request) {
        Usuario usuario = service.registrar(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.paraResponse(usuario));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Retorna os dados do usuário autenticado",
            description = "Retorna login, perfis, status ativo e o id do cliente vinculado, se houver.")
    public UsuarioResponse me() {
        return mapper.paraResponse(service.buscarOuFalhar(autorizacaoService.idUsuarioAtual()));
    }

    @GetMapping("/me/cliente")
    @PreAuthorize("hasRole('CLIENTE')")
    @Operation(summary = "Consulta o cadastro de cliente do usuário CLIENTE autenticado",
            description = "Retorna exclusivamente os dados do Cliente vinculado ao usuário autenticado com perfil CLIENTE.")
    public ClienteResponse meuCliente() {
        return clienteMapper.paraResponse(service.buscarClienteDoUsuarioAtual());
    }

    @PostMapping("/me/cliente")
    @PreAuthorize("hasRole('CLIENTE')")
    @Operation(summary = "Cria e vincula o cadastro de cliente ao usuário CLIENTE autenticado",
            description = "Permite que um usuário CLIENTE legado sem vínculo crie seu próprio Cliente e o associe à conta. Bloqueia se já houver vínculo ou se o CPF já estiver cadastrado.")
    public ResponseEntity<ClienteResponse> vincularMeuCliente(@Valid @RequestBody ClienteRequest request,
                                                              UriComponentsBuilder builder) {
        Cliente cliente = service.vincularClienteAoUsuarioAtual(request);
        URI uri = builder.path("/auth/me/cliente").build().toUri();
        return ResponseEntity.created(uri).body(clienteMapper.paraResponse(cliente));
    }
}
