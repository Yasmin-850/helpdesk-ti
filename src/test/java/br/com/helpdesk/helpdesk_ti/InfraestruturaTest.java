package br.com.helpdesk.helpdesk_ti;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

import br.com.helpdesk.helpdesk_ti.config.AuthInterceptor;
import br.com.helpdesk.helpdesk_ti.config.DadosIniciais;
import br.com.helpdesk.helpdesk_ti.config.WebConfig;
import br.com.helpdesk.helpdesk_ti.controller.ChamadoController;
import br.com.helpdesk.helpdesk_ti.dto.UsuarioSessao;
import br.com.helpdesk.helpdesk_ti.exception.GlobalExceptionHandler;
import br.com.helpdesk.helpdesk_ti.model.Chamado;
import br.com.helpdesk.helpdesk_ti.service.UsuarioService;
import jakarta.servlet.http.HttpSession;

class InfraestruturaTest {
    @Test
    void interceptorRejeitaRequisicaoSemUsuario() throws Exception {
        var interceptor = new AuthInterceptor();
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
        assertNull(request.getSession(false));

        var sessao = new MockHttpSession();
        request.setSession(sessao);
        response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());

        sessao.setAttribute("usuario", new UsuarioSessao(1L, "Ana", "ana@example.test", "ADMIN", "TI"));
        response = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals(200, response.getStatus());
    }

    @Test
    void registraInterceptorParaRotasPrivadas() {
        var interceptor = new AuthInterceptor();
        var registro = spy(new InterceptorRegistry());
        new WebConfig(interceptor).addInterceptors(registro);
        verify(registro).addInterceptor(interceptor);
    }

    @Test
    void inicializaOsDoisPerfisDoSistema() {
        var service = mock(UsuarioService.class);
        new DadosIniciais(service).run();
        verify(service).criarSeNaoExiste(eq("Suporte TI"), eq("admin@helpdesk.local"),
                anyString(), eq("ADMIN"), eq("TI"));
        verify(service).criarSeNaoExiste(eq("Usuário Teste"), eq("usuario@helpdesk.local"),
                anyString(), eq("SOLICITANTE"), eq("Geral"));
    }

    @Test
    void converteExcecoesDeDominioEInternasEmRespostas() {
        var handler = new GlobalExceptionHandler();
        var dominio = handler.tratarResponseStatusException(
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Chamado não encontrado"));
        assertEquals(HttpStatus.NOT_FOUND, dominio.getStatusCode());
        assertEquals(404, dominio.getBody().get("status"));
        assertEquals("Chamado não encontrado", dominio.getBody().get("erro"));
        assertInstanceOf(LocalDateTime.class, dominio.getBody().get("dataHora"));

        var inesperado = handler.tratarErroGeral(new IllegalStateException("detalhe interno"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, inesperado.getStatusCode());
        assertEquals(500, inesperado.getBody().get("status"));
        assertEquals("Erro interno do servidor", inesperado.getBody().get("erro"));
    }

    @Test
    void devolveMensagensDeValidacaoPorCampo() throws Exception {
        Method metodo = ChamadoController.class.getMethod("criar", Chamado.class, HttpSession.class);
        var resultado = new BeanPropertyBindingResult(new Chamado(), "chamado");
        resultado.addError(new FieldError("chamado", "titulo", "Título obrigatório"));
        resultado.addError(new FieldError("chamado", "setor", "Setor obrigatório"));
        var excecao = new MethodArgumentNotValidException(new MethodParameter(metodo, 0), resultado);
        var resposta = new GlobalExceptionHandler().tratarValidacao(excecao);
        assertEquals(HttpStatus.BAD_REQUEST, resposta.getStatusCode());
        assertEquals("Erro de validação", resposta.getBody().get("erro"));
        assertEquals(Map.of("titulo", "Título obrigatório", "setor", "Setor obrigatório"),
                resposta.getBody().get("campos"));
    }
}
