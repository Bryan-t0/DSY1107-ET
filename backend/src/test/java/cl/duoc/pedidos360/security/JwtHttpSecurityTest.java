package cl.duoc.pedidos360.security;

import java.time.Instant;
import java.util.List;
import cl.duoc.pedidos360.controller.DatosController;
import cl.duoc.pedidos360.controller.PedidoController;
import cl.duoc.pedidos360.messaging.PedidoEventProducer;
import cl.duoc.pedidos360.repository.PedidoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers={PedidoController.class, DatosController.class}, properties={
    "app.jwt.issuer=https://cognito-idp.us-east-1.amazonaws.com/test_pool",
    "app.jwt.client-id=test-client"
})
@Import(SecurityConfig.class)
class JwtHttpSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean PedidoRepository repository;
    @MockitoBean PedidoEventProducer producer;

    private Jwt token(String value, String role) {
        return Jwt.withTokenValue(value).header("alg","RS256").subject("usuario-test")
            .claim("cognito:groups",List.of(role)).claim("scope","openid")
            .claim("client_id","test-client").claim("token_use","access")
            .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
    }

    @Test void rejectsMissingAndInvalidBearer() throws Exception {
        mvc.perform(get("/pedidos")).andExpect(status().isUnauthorized());
        when(decoder.decode("invalid")).thenThrow(new BadJwtException("firma invalida"));
        mvc.perform(get("/pedidos").header("Authorization","Bearer invalid")).andExpect(status().isUnauthorized());
    }
    @Test void enforcesApplicantAndApproverRoles() throws Exception {
        when(decoder.decode("requester")).thenReturn(token("requester","SOLICITANTE"));
        when(decoder.decode("approver")).thenReturn(token("approver","APROBADOR"));
        mvc.perform(get("/pedidos").header("Authorization","Bearer requester")).andExpect(status().isOk());
        mvc.perform(get("/datos").header("Authorization","Bearer requester")).andExpect(status().isForbidden());
        mvc.perform(put("/pedidos/1/aprobar").header("Authorization","Bearer requester")).andExpect(status().isForbidden());
        mvc.perform(get("/datos").header("Authorization","Bearer approver")).andExpect(status().isOk())
            .andExpect(jsonPath("$.mensaje").value("Acceso autorizado a Pedidos360"));
    }
}
