package br.com.helpdesk.helpdesk_ti;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootTest(
        useMainMethod = SpringBootTest.UseMainMethod.ALWAYS,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:helpdesk-test",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.h2.console.enabled=false"
        })
class HelpdeskTiApplicationTests {
    @Autowired
    private ConfigurableApplicationContext contexto;

    @Test
    void iniciaAplicacaoComBancoEmMemoria() {
        assertTrue(contexto.isActive());
    }
}
