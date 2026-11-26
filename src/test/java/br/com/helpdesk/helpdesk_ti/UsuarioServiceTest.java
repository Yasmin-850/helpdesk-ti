package br.com.helpdesk.helpdesk_ti;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import br.com.helpdesk.helpdesk_ti.dto.UsuarioResumo;
import br.com.helpdesk.helpdesk_ti.model.Usuario;
import br.com.helpdesk.helpdesk_ti.repository.UsuarioRepository;
import br.com.helpdesk.helpdesk_ti.service.UsuarioService;

class UsuarioServiceTest {
    private static final String EMAIL = "ana@example.test";
    private static final String SENHA = "senha-ficticia";
    private static final String HASH = new BCryptPasswordEncoder().encode(SENHA);
    private static final String ADMIN = "ADMIN";
    private static final String SOLICITANTE = "SOLICITANTE";

    private final UsuarioRepository repo = mock(UsuarioRepository.class);
    private final UsuarioService service = new UsuarioService(repo);

    private Usuario usuario(Long id, String nome, String perfil) {
        var usuario = new Usuario();
        usuario.setId(id);
        usuario.setNome(nome);
        usuario.setEmail(EMAIL);
        usuario.setSenha(HASH);
        usuario.setPerfil(perfil);
        usuario.setSetor("TI");
        return usuario;
    }

    private Usuario encontrado(String perfil) {
        var usuario = usuario(1L, "Ana", perfil);
        when(repo.findById(1L)).thenReturn(Optional.of(usuario));
        return usuario;
    }

    private void salvarComId() {
        when(repo.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuario = invocation.getArgument(0);
            usuario.setId(1L);
            return usuario;
        });
    }

    private void erro(HttpStatus status, org.junit.jupiter.api.function.Executable acao) {
        assertEquals(status, assertThrows(ResponseStatusException.class, acao).getStatusCode());
    }

    @Test
    void autenticaComSenhaCorretaERejeitaCredenciaisInvalidas() {
        var usuario = usuario(1L, "Ana", ADMIN);
        when(repo.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(usuario));
        assertNull(service.autenticar(null, SENHA));
        assertNull(service.autenticar(EMAIL, null));
        assertNull(service.autenticar("inexistente@example.test", SENHA));
        assertNull(service.autenticar(EMAIL, "senha incorreta"));
        assertSame(usuario, service.autenticar(" " + EMAIL + " ", SENHA));
    }

    @Test
    void criaUsuarioInicialApenasUmaVez() {
        salvarComId();
        var criado = service.criarSeNaoExiste("Ana", EMAIL, SENHA, ADMIN, "TI");
        assertTrue(new BCryptPasswordEncoder().matches(SENHA, criado.getSenha()));
        when(repo.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(criado));
        assertSame(criado, service.criarSeNaoExiste("Outro nome", EMAIL, SENHA, ADMIN, "Outro setor"));
        verify(repo).save(criado);
    }

    @Test
    void consultaResumosETrataUsuarioInexistente() {
        var usuario = encontrado(ADMIN);
        when(repo.findAll()).thenReturn(List.of(usuario));
        when(repo.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(usuario));
        var esperado = new UsuarioResumo(1L, "Ana", EMAIL, ADMIN, "TI");
        assertEquals(List.of(esperado), service.listar());
        assertEquals(esperado, service.buscarResumo(1L));
        assertEquals(esperado, service.buscarPorEmail(EMAIL));
        erro(HttpStatus.NOT_FOUND, () -> service.buscarResumo(2L));
        erro(HttpStatus.NOT_FOUND, () -> service.buscarPorEmail("inexistente@example.test"));
    }

    @ParameterizedTest
    @CsvSource(value = {"NIL,a@b.test,123456", "' ',a@b.test,123456",
            "Ana,NIL,123456", "Ana,' ',123456", "Ana,a@b.test,NIL",
            "Ana,a@b.test,123"}, nullValues = "NIL")
    void rejeitaCadastroIncompleto(String nome, String email, String senha) {
        erro(HttpStatus.BAD_REQUEST, () -> service.criar(nome, email, senha, null, null));
        verifyNoInteractions(repo);
    }

    @ParameterizedTest
    @CsvSource(value = {"NIL,a@b.test", "' ',a@b.test", "Ana,NIL", "Ana,' '"}, nullValues = "NIL")
    void rejeitaEdicaoSemNomeOuEmail(String nome, String email) {
        encontrado(ADMIN);
        erro(HttpStatus.BAD_REQUEST, () -> service.editarMeuPerfil(1L, nome, email, "TI"));
        verify(repo, never()).save(any());
    }

    @Test
    void normalizaCadastroEUsaPerfilPadrao() {
        salvarComId();
        assertEquals(new UsuarioResumo(1L, "Ana", EMAIL, SOLICITANTE, "TI"),
                service.criar(" Ana ", " ANA@EXAMPLE.TEST ", SENHA, null, " TI "));
        verify(repo).save(argThat(usuario -> new BCryptPasswordEncoder().matches(SENHA, usuario.getSenha())));
        erro(HttpStatus.BAD_REQUEST, () -> service.criar("Ana", EMAIL, SENHA, "DESCONHECIDO", "TI"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void exigeSetorNoCadastroENasEdicoes(String setor) {
        var usuario = encontrado(ADMIN);

        erro(HttpStatus.BAD_REQUEST, () -> service.criar("Ana", EMAIL, SENHA, ADMIN, setor));
        erro(HttpStatus.BAD_REQUEST, () -> service.editar(1L, "Novo nome", EMAIL, ADMIN, setor, 1L));
        erro(HttpStatus.BAD_REQUEST, () -> service.editarMeuPerfil(1L, "Novo nome", EMAIL, setor));

        assertEquals("Ana", usuario.getNome());
        verify(repo, never()).save(any());
    }

    @Test
    void rejeitaEmailENomeDuplicados() {
        var outro = usuario(2L, "Ana", SOLICITANTE);
        when(repo.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(outro));
        erro(HttpStatus.CONFLICT, () -> service.criar("Ana", EMAIL, SENHA, SOLICITANTE, "TI"));
    }

    @Test
    void validaIdentidadeAoVerificarDuplicatas() {
        var proprio = encontrado(ADMIN);
        var outro = usuario(2L, "Bruno", SOLICITANTE);
        when(repo.findAll()).thenReturn(List.of(proprio, outro));
        when(repo.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(proprio));
        erro(HttpStatus.CONFLICT, () -> service.criar(" Bruno ", "bruno@example.test", SENHA, SOLICITANTE, "TI"));
        erro(HttpStatus.CONFLICT, () -> service.editarMeuPerfil(1L, "Bruno", EMAIL, "TI"));
        when(repo.findByEmailIgnoreCase("bruno@example.test")).thenReturn(Optional.of(outro));
        erro(HttpStatus.CONFLICT, () -> service.editarMeuPerfil(1L, "Ana", "bruno@example.test", "TI"));
        salvarComId();
        assertEquals(new UsuarioResumo(1L, "Ana", EMAIL, ADMIN, "Suporte"),
                service.editarMeuPerfil(1L, " Ana ", EMAIL, " Suporte "));
        assertEquals(ADMIN, service.editar(1L, "Ana", EMAIL, null, "TI", 1L).perfil());
    }

    @Test
    void protegePerfilDoUltimoAdminEDoAdminConectado() {
        encontrado(ADMIN);
        when(repo.countByPerfil(ADMIN)).thenReturn(1L, 2L, 2L);
        erro(HttpStatus.BAD_REQUEST, () -> service.editar(1L, "Ana", EMAIL, SOLICITANTE, "TI", 2L));
        erro(HttpStatus.BAD_REQUEST, () -> service.editar(1L, "Ana", EMAIL, SOLICITANTE, "TI", 1L));
        salvarComId();
        assertEquals(SOLICITANTE, service.editar(1L, "Ana", EMAIL, " solicitante ", "TI", 2L).perfil());
        assertEquals(ADMIN, service.editar(1L, "Ana", EMAIL, ADMIN, "TI", 1L).perfil());
    }

    @Test
    void protegeUsuarioConectadoEUltimoAdminContraExclusao() {
        var admin = encontrado(ADMIN);
        erro(HttpStatus.BAD_REQUEST, () -> service.excluir(null, 2L));
        erro(HttpStatus.BAD_REQUEST, () -> service.excluir(1L, 1L));
        when(repo.countByPerfil(ADMIN)).thenReturn(1L, 2L);
        erro(HttpStatus.BAD_REQUEST, () -> service.excluir(1L, 2L));
        service.excluir(1L, 2L);
        verify(repo).delete(admin);
        var solicitante = encontrado(SOLICITANTE);
        service.excluir(1L, 2L);
        verify(repo).delete(solicitante);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc"})
    void rejeitaNovaSenhaCurtaOuAusente(String nova) {
        encontrado(ADMIN);
        erro(HttpStatus.BAD_REQUEST, () -> service.alterarSenha(1L, SENHA, nova));
        verify(repo, never()).save(any());
    }

    @Test
    void trocaSenhaSomenteComConfirmacaoDaSenhaAtual() {
        var usuario = encontrado(ADMIN);
        erro(HttpStatus.BAD_REQUEST, () -> service.alterarSenha(1L, null, "nova-senha"));
        erro(HttpStatus.BAD_REQUEST, () -> service.alterarSenha(1L, "incorreta", "nova-senha"));
        service.alterarSenha(1L, SENHA, "nova-senha");
        assertTrue(new BCryptPasswordEncoder().matches("nova-senha", usuario.getSenha()));
        verify(repo).save(usuario);
    }
}
