package br.com.helpdesk.helpdesk_ti;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import br.com.helpdesk.helpdesk_ti.model.Chamado;

class ChamadoModelTest {
    @Test
    void preservaOsDadosDoChamadoAoConstruirEEditar() {
        var chamado = new Chamado(1L, "Monitor", "Sem imagem", "Ana", "TI", "ALTA", "ABERTO");
        assertEquals(1L, chamado.getId());
        assertEquals("Monitor", chamado.getTitulo());
        assertEquals("Sem imagem", chamado.getDescricao());
        assertEquals("Ana", chamado.getSolicitante());
        assertEquals("TI", chamado.getSetor());
        assertEquals("ALTA", chamado.getPrioridade());
        assertEquals("ABERTO", chamado.getStatus());

        chamado.setTitulo("Teclado");
        chamado.setDescricao("Tecla solta");
        chamado.setPrioridade("BAIXA");
        assertEquals("Teclado", chamado.getTitulo());
        assertEquals("Tecla solta", chamado.getDescricao());
        assertEquals("BAIXA", chamado.getPrioridade());
    }
}
