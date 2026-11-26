package br.com.helpdesk.helpdesk_ti;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.server.ResponseStatusException;

import br.com.helpdesk.helpdesk_ti.controller.ChamadoController;
import br.com.helpdesk.helpdesk_ti.dto.UsuarioResumo;
import br.com.helpdesk.helpdesk_ti.dto.UsuarioSessao;
import br.com.helpdesk.helpdesk_ti.model.Chamado;
import br.com.helpdesk.helpdesk_ti.repository.ChamadoRepository;
import br.com.helpdesk.helpdesk_ti.service.ChamadoService;
import br.com.helpdesk.helpdesk_ti.service.UsuarioService;

class ChamadoFluxosTest {
    private static final String EMAIL = "ana@example.test";
    private final ChamadoService chamados = mock(ChamadoService.class);
    private final UsuarioService usuarios = mock(UsuarioService.class);
    private final ChamadoController controller = new ChamadoController(chamados, usuarios);
    private final MockHttpSession admin = sessao("ADMIN", "TI");

    private MockHttpSession sessao(String perfil, String setor) {
        var sessao = new MockHttpSession();
        sessao.setAttribute("usuario", new UsuarioSessao(1L, "Ana", EMAIL, perfil, setor));
        return sessao;
    }

    private Chamado chamado(String email, String status) {
        var chamado = new Chamado();
        chamado.setId(3L);
        chamado.setTitulo("Impressora");
        chamado.setDescricao("Sem conexão");
        chamado.setPrioridade("ALTA");
        chamado.setCriadorEmail(email);
        chamado.setStatus(status);
        return chamado;
    }

    private void ecoarSalvamento() {
        when(chamados.salvar(any(Chamado.class))).thenAnswer(invocacao -> invocacao.getArgument(0));
    }

    private void erro(HttpStatus status, org.junit.jupiter.api.function.Executable acao) {
        assertEquals(status, assertThrows(ResponseStatusException.class, acao).getStatusCode());
    }

    @Test
    void listaSomenteChamadosDoSolicitanteEExigeSessao() {
        var chamado = chamado(EMAIL, "ABERTO");
        when(chamados.buscarPorCriadorEmail(EMAIL)).thenReturn(List.of(chamado));
        assertEquals(List.of(chamado), controller.listarTodos(sessao("SOLICITANTE", "TI")));
        erro(HttpStatus.UNAUTHORIZED, () -> controller.listarTodos(new MockHttpSession()));
        verify(chamados, never()).listarTodos();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"outro@example.test"})
    void impedeConsultaDeChamadoSemVinculoComSolicitante(String email) {
        when(chamados.buscarPorId(3L)).thenReturn(chamado(email, "ABERTO"));
        erro(HttpStatus.FORBIDDEN, () -> controller.buscarPorId(3L, sessao("SOLICITANTE", "TI")));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"TI"})
    void criaChamadoDoSolicitanteComIdentidadeDaSessao(String setor) {
        ecoarSalvamento();
        var chamado = chamado("outro@example.test", "FECHADO");
        chamado.setSetor("Recepção");
        var salvo = controller.criar(chamado, sessao("SOLICITANTE", setor));
        assertNull(salvo.getId());
        assertEquals(EMAIL, salvo.getCriadorEmail());
        assertEquals("Ana", salvo.getSolicitante());
        assertEquals("ABERTO", salvo.getStatus());
        assertEquals("TI".equals(setor) ? "TI" : "Recepção", salvo.getSetor());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void exigeSolicitanteEmCriacaoEEdicaoAdministrativa(String email) {
        when(chamados.buscarPorId(3L)).thenReturn(chamado(EMAIL, "ABERTO"));
        erro(HttpStatus.BAD_REQUEST, () -> controller.criar(chamado(email, null), admin));
        erro(HttpStatus.BAD_REQUEST, () -> controller.atualizar(3L, chamado(email, null), admin));
        verify(chamados, never()).salvar(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"FECHADO"})
    void criaChamadoAdministrativoComDadosDoSolicitante(String status) {
        ecoarSalvamento();
        String setor = "FECHADO".equals(status) ? "TI" : null;
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(new UsuarioResumo(2L, "Ana", EMAIL, "SOLICITANTE", setor));
        var salvo = controller.criar(chamado(EMAIL, status), admin);
        assertEquals("Ana", salvo.getSolicitante());
        assertEquals(setor == null ? "" : setor, salvo.getSetor());
        assertEquals("FECHADO".equals(status) ? "FECHADO" : "ABERTO", salvo.getStatus());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"TI"})
    void administradorPodeEditarSolicitanteSemAlterarStatus(String setor) {
        ecoarSalvamento();
        when(chamados.buscarPorId(3L)).thenReturn(chamado("anterior@example.test", "ABERTO"));
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(new UsuarioResumo(2L, "Ana", EMAIL, "SOLICITANTE", setor));
        var salvo = controller.atualizar(3L, chamado(EMAIL, "FECHADO"), admin);
        assertEquals(EMAIL, salvo.getCriadorEmail());
        assertEquals(setor == null ? "" : setor, salvo.getSetor());
        assertEquals("ABERTO", salvo.getStatus());
    }

    @Test
    void solicitantePodeEditarProprioChamadoSemTrocarIdentidadeOuStatus() {
        ecoarSalvamento();
        var original = chamado("ANA@EXAMPLE.TEST", "ABERTO");
        original.setSolicitante("Ana");
        var dados = chamado("outro@example.test", "FECHADO");
        dados.setTitulo("Monitor");
        dados.setDescricao("Sem imagem");
        dados.setPrioridade("BAIXA");
        when(chamados.buscarPorId(3L)).thenReturn(original);
        var salvo = controller.atualizar(3L, dados, sessao("SOLICITANTE", "TI"));
        assertEquals("Monitor", salvo.getTitulo());
        assertEquals("Sem imagem", salvo.getDescricao());
        assertEquals("BAIXA", salvo.getPrioridade());
        assertEquals("ABERTO", salvo.getStatus());
        assertEquals("Ana", salvo.getSolicitante());
        assertEquals("ANA@EXAMPLE.TEST", salvo.getCriadorEmail());
    }

    @ParameterizedTest
    @ValueSource(strings = {" aberto ", " em_andamento ", " fechado "})
    void administradorAlteraStatusParaValoresPermitidos(String status) {
        ecoarSalvamento();
        when(chamados.buscarPorId(3L)).thenReturn(chamado(EMAIL, "ABERTO"));
        assertEquals(status.trim().toUpperCase(), controller.alterarStatus(3L, status, admin).getStatus());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"INEXISTENTE"})
    void rejeitaStatusInvalido(String status) {
        when(chamados.buscarPorId(3L)).thenReturn(chamado(EMAIL, "ABERTO"));
        erro(HttpStatus.BAD_REQUEST, () -> controller.alterarStatus(3L, status, admin));
        verify(chamados, never()).salvar(any());
    }

    @Test
    void solicitantePodeAlterarStatusDoProprioChamado() {
        ecoarSalvamento();
        var original = chamado(EMAIL, "ABERTO");
        when(chamados.buscarPorId(3L)).thenReturn(original);

        var atualizado = controller.alterarStatus(3L, "FECHADO", sessao("SOLICITANTE", "TI"));

        assertEquals("FECHADO", atualizado.getStatus());
        verify(chamados).salvar(original);
    }

    @Test
    void solicitanteNaoPodeAlterarStatusDeTerceirosNemExcluirChamados() {
        var solicitante = sessao("SOLICITANTE", "TI");
        var chamadoDeTerceiro = chamado("outro@example.test", "ABERTO");
        when(chamados.buscarPorId(3L)).thenReturn(chamadoDeTerceiro);

        erro(HttpStatus.FORBIDDEN, () -> controller.alterarStatus(3L, "FECHADO", solicitante));
        erro(HttpStatus.FORBIDDEN, () -> controller.excluir(3L, solicitante));

        assertEquals("ABERTO", chamadoDeTerceiro.getStatus());
        verify(chamados).buscarPorId(3L);
        verifyNoMoreInteractions(chamados);
    }

    @Test
    void servicoConsultaRepositorioPeloEmailDoCriador() {
        var repo = mock(ChamadoRepository.class);
        var esperados = List.of(chamado(EMAIL, "ABERTO"));
        when(repo.findByCriadorEmailIgnoreCase(EMAIL)).thenReturn(esperados);
        assertEquals(esperados, new ChamadoService(repo).buscarPorCriadorEmail(EMAIL));
    }
}
