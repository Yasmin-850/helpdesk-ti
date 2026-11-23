package br.com.helpdesk.helpdesk_ti;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.server.ResponseStatusException;

import br.com.helpdesk.helpdesk_ti.controller.AuthController;
import br.com.helpdesk.helpdesk_ti.controller.PaginaController;
import br.com.helpdesk.helpdesk_ti.controller.UsuarioController;
import br.com.helpdesk.helpdesk_ti.dto.*;
import br.com.helpdesk.helpdesk_ti.model.Usuario;
import br.com.helpdesk.helpdesk_ti.service.UsuarioService;

class UsuarioControllersTest {
    private static final String EMAIL = "ana@example.test";
    private final UsuarioService service = mock(UsuarioService.class);
    private final UsuarioController controller = new UsuarioController(service);
    private final UsuarioResumo resumo = new UsuarioResumo(1L, "Ana", EMAIL, "ADMIN", "TI");
    private final EditarUsuarioRequest edicao = new EditarUsuarioRequest("Ana", EMAIL, "ADMIN", "TI");

    private MockHttpSession sessao(String perfil) {
        var sessao = new MockHttpSession();
        sessao.setAttribute("usuario", new UsuarioSessao(1L, "Ana", EMAIL, perfil, "TI"));
        return sessao;
    }

    private void erro(HttpStatus status, org.junit.jupiter.api.function.Executable acao) {
        assertEquals(status, assertThrows(ResponseStatusException.class, acao).getStatusCode());
    }

    @Test
    void loginCriaSessaoELogoutEncerraSessao() {
        var auth = new AuthController(service);
        var sessao = new MockHttpSession();
        var credenciais = new LoginRequest(EMAIL, "senha-ficticia");
        erro(HttpStatus.UNAUTHORIZED, () -> auth.me(sessao));
        erro(HttpStatus.UNAUTHORIZED, () -> auth.login(credenciais, sessao));
        assertNull(sessao.getAttribute("usuario"));

        var usuario = new Usuario("Ana", EMAIL, "hash", "ADMIN", "TI");
        usuario.setId(1L);
        when(service.autenticar(EMAIL, "senha-ficticia")).thenReturn(usuario);
        var esperado = new UsuarioSessao(1L, "Ana", EMAIL, "ADMIN", "TI");
        assertEquals(esperado, auth.login(credenciais, sessao));
        assertEquals(esperado, auth.me(sessao));
        auth.logout(sessao);
        assertTrue(sessao.isInvalid());
    }

    @Test
    void selecionaPaginasDeAcordoComSessaoEPerfil() {
        var paginas = new PaginaController();
        var anonimo = new MockHttpSession();
        var admin = sessao("ADMIN");
        assertEquals("redirect:/login", paginas.paginaInicial(anonimo));
        assertEquals("index", paginas.paginaInicial(admin));
        assertEquals("login", paginas.login(anonimo));
        assertEquals("redirect:/", paginas.login(admin));
        assertEquals("redirect:/login", paginas.usuarios(anonimo));
        assertEquals("usuarios", paginas.usuarios(admin));
        assertEquals("redirect:/", paginas.usuarios(sessao("SOLICITANTE")));
    }

    @Test
    void administradorGerenciaUsuarios() {
        var sessao = sessao("admin");
        var novo = new NovoUsuarioRequest("Ana", EMAIL, "senha-ficticia", "ADMIN", "TI");
        when(service.listar()).thenReturn(List.of(resumo));
        when(service.buscarResumo(2L)).thenReturn(resumo);
        when(service.criar("Ana", EMAIL, "senha-ficticia", "ADMIN", "TI")).thenReturn(resumo);
        when(service.editar(2L, "Ana", EMAIL, "ADMIN", "TI", 1L)).thenReturn(resumo);
        assertEquals(List.of(resumo), controller.listar(sessao));
        assertSame(resumo, controller.buscar(2L, sessao));
        assertSame(resumo, controller.criar(novo, sessao));
        assertSame(resumo, controller.editar(2L, edicao, sessao));
        controller.excluir(2L, sessao);
        verify(service).excluir(2L, 1L);
    }

    @Test
    void rotasAdministrativasExigemSessaoEPerfil() {
        var anonimo = new MockHttpSession();
        var solicitante = sessao("SOLICITANTE");
        erro(HttpStatus.UNAUTHORIZED, () -> controller.listar(anonimo));
        erro(HttpStatus.FORBIDDEN, () -> controller.listar(solicitante));
        erro(HttpStatus.FORBIDDEN, () -> controller.editarMeuPerfil(edicao, solicitante));
        verifyNoInteractions(service);
    }

    @Test
    void solicitantePodeConsultarPerfilETrocarSenha() {
        var solicitante = sessao("SOLICITANTE");
        var proprio = new UsuarioResumo(1L, "Ana", EMAIL, "SOLICITANTE", "TI");
        when(service.buscarResumo(1L)).thenReturn(proprio);
        assertSame(proprio, controller.meuPerfil(solicitante));
        controller.alterarSenha(new AlterarSenhaRequest("senha-antiga", "senha-nova"), solicitante);
        verify(service).alterarSenha(1L, "senha-antiga", "senha-nova");
    }

    @Test
    void atualizarPerfilAdministrativoAtualizaSessao() {
        var sessao = sessao("ADMIN");
        var atualizado = new UsuarioResumo(1L, "Ana Silva", EMAIL, "ADMIN", "Suporte");
        var dados = new EditarUsuarioRequest("Ana Silva", EMAIL, null, "Suporte");
        when(service.editarMeuPerfil(1L, "Ana Silva", EMAIL, "Suporte")).thenReturn(atualizado);
        assertSame(atualizado, controller.editarMeuPerfil(dados, sessao));
        assertEquals(new UsuarioSessao(1L, "Ana Silva", EMAIL, "ADMIN", "Suporte"),
                sessao.getAttribute("usuario"));
    }
}
