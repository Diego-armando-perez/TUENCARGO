package com.tuencargo.infrastructure.web;

import com.tuencargo.application.ports.in.OrderUseCase;
import com.tuencargo.application.ports.in.PreAlertUseCase;
import com.tuencargo.application.ports.in.WarehouseRateUseCase;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.domain.model.OrderStatus;
import com.tuencargo.domain.model.PreAlert;
import com.tuencargo.domain.model.User;
import com.tuencargo.domain.model.WarehouseRate;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tuencargo-webmvc;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tuencargo.security.expose-verification-link=true",
        "tuencargo.integrations.fx=mock"
})
class WebSecurityAndFlowMockMvcTest {

    private static final Pattern CSRF_PATTERN =
            Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private UserRepositoryPort users;

    @Autowired
    private OrderUseCase orders;

    @Autowired
    private PreAlertUseCase preAlerts;

    @Autowired
    private WarehouseRateUseCase rates;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void rutasPublicasYProteccionSinSesion() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));

        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"));

        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"));

        mockMvc.perform(get("/quotations"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void rbacRestringeAdminCon403AlClienteYExigeCsrf() throws Exception {
        MockHttpSession userSession = login("cliente@tuencargo.com", "Cliente123*");

        mockMvc.perform(get("/admin").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/rates").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/orders").session(userSession))
                .andExpect(status().isForbidden());

        // POST sin token CSRF debe ser rechazado con 403
        mockMvc.perform(post("/quotations")
                        .session(userSession)
                        .param("url", "https://www.amazon.com/dp/NOCSRF"))
                .andExpect(status().isForbidden());

        // Usuario ya autenticado en /login o /register redirige al panel
        mockMvc.perform(get("/login").session(userSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
        mockMvc.perform(get("/register").session(userSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        MockHttpSession adminSession = login("admin@tuencargo.com", "Admin123*");
        mockMvc.perform(get("/admin").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/home"));
        mockMvc.perform(get("/admin/rates").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/rates"));
        mockMvc.perform(get("/admin/orders").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/orders"));
    }

    @Test
    void registroBloqueaLoginSinVerificarYPermiteIngresarTrasActivar() throws Exception {
        String email = "nuevo-" + UUID.randomUUID().toString().substring(0, 8) + "@tuencargo.test";

        MvcResult regForm = mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession anonSession = (MockHttpSession) regForm.getRequest().getSession(true);
        String csrf = extractCsrf(regForm);

        // Contraseñas que no coinciden vuelven al formulario
        mockMvc.perform(post("/register").session(anonSession)
                        .param("_csrf", csrf)
                        .param("fullName", "Usuario Nuevo")
                        .param("email", email)
                        .param("password", "Clave123*")
                        .param("confirmPassword", "OtraClave123*"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"));

        // Registro válido
        MvcResult registered = mockMvc.perform(post("/register").session(anonSession)
                        .param("_csrf", csrf)
                        .param("fullName", "Usuario Nuevo")
                        .param("email", email)
                        .param("password", "Clave123*")
                        .param("confirmPassword", "Clave123*"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered"))
                .andReturn();
        String verificationLink = (String) registered.getFlashMap().get("verificationLink");
        assertNotNull(verificationLink);

        // Sin verificar el login debe fallar
        MvcResult loginPage = mockMvc.perform(get("/login")).andReturn();
        MockHttpSession unverifiedSession = (MockHttpSession) loginPage.getRequest().getSession(true);
        mockMvc.perform(post("/login").session(unverifiedSession)
                        .param("_csrf", extractCsrf(loginPage))
                        .param("username", email)
                        .param("password", "Clave123*"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        // Token inválido falla
        mockMvc.perform(get("/verify").param("token", "invalido"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?verifyError"));

        // Activar cuenta y entrar con éxito
        mockMvc.perform(get(verificationLink))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?verified"));

        MockHttpSession verifiedSession = login(email, "Clave123*");
        mockMvc.perform(get("/").session(verifiedSession))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));
    }

    @Test
    void flujoCompletoClienteAdminAislamientoYPreAlertas() throws Exception {
        MockHttpSession clientSession = login("cliente@tuencargo.com", "Cliente123*");
        User client = users.findByEmail("cliente@tuencargo.com").orElseThrow();

        // Panel autenticado, cotizaciones, nueva cotización (inválida y válida)
        mockMvc.perform(get("/").session(clientSession)).andExpect(status().isOk());
        mockMvc.perform(get("/quotations").session(clientSession)).andExpect(status().isOk());
        MvcResult qForm = mockMvc.perform(get("/quotations/new").session(clientSession))
                .andExpect(status().isOk()).andReturn();
        String csrf = extractCsrf(qForm);

        mockMvc.perform(post("/quotations").session(clientSession)
                        .param("_csrf", csrf)
                        .param("url", "ftp://invalido"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotations/form"));

        MvcResult qCreated = mockMvc.perform(post("/quotations").session(clientSession)
                        .param("_csrf", csrf)
                        .param("url", "https://www.amazon.com/dp/MOCKMVC01"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long quotationId = extractIdFromLocation(qCreated);

        mockMvc.perform(get("/quotations/" + quotationId).session(clientSession))
                .andExpect(status().isOk())
                .andExpect(view().name("quotations/detail"));
        mockMvc.perform(get("/quotations/" + quotationId + "/compare").session(clientSession))
                .andExpect(status().isOk())
                .andExpect(view().name("quotations/compare"));

        // Confirmar pedido desde cotización
        MvcResult orderCreated = mockMvc.perform(post("/quotations/" + quotationId + "/orders").session(clientSession)
                        .param("_csrf", csrf))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long orderId = extractIdFromLocation(orderCreated);

        mockMvc.perform(get("/orders").session(clientSession)).andExpect(status().isOk());
        mockMvc.perform(get("/orders/" + orderId).session(clientSession))
                .andExpect(status().isOk())
                .andExpect(view().name("orders/detail"));

        // Aislamiento: otro usuario autenticado recibe 404 en cotización y pedido ajenos
        String otherEmail = "otro-" + UUID.randomUUID().toString().substring(0, 8) + "@tuencargo.test";
        registerAndVerify(otherEmail, "Clave123*");
        MockHttpSession otherSession = login(otherEmail, "Clave123*");
        mockMvc.perform(get("/quotations/" + quotationId).session(otherSession))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/message"));
        mockMvc.perform(get("/orders/" + orderId).session(otherSession))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/message"));

        // Pago con medio inválido, pago rechazado y pago aprobado
        mockMvc.perform(post("/orders/" + orderId + "/pay").session(clientSession)
                        .param("_csrf", csrf)
                        .param("method", "INVALIDO")
                        .param("document", "1020304050"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/orders/" + orderId + "/pay").session(clientSession)
                        .param("_csrf", csrf)
                        .param("method", "PSE")
                        .param("document", "1020304059"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/orders/" + orderId + "/pay").session(clientSession)
                        .param("_csrf", csrf)
                        .param("method", "PSE")
                        .param("document", "1020304050"))
                .andExpect(status().is3xxRedirection());
        assertEquals(OrderStatus.COMPRADO, orders.get(orderId).status());

        // Pre-alertas (inválida y válida) + buzón de notificaciones
        mockMvc.perform(get("/prealerts").session(clientSession)).andExpect(status().isOk());
        mockMvc.perform(get("/prealerts/new").session(clientSession)).andExpect(status().isOk());
        mockMvc.perform(post("/prealerts").session(clientSession)
                        .param("_csrf", csrf)
                        .param("trackingNumber", "AB")
                        .param("store", "")
                        .param("description", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("prealerts/form"));

        String tracking = "1Z999AA" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        mockMvc.perform(post("/prealerts").session(clientSession)
                        .param("_csrf", csrf)
                        .param("trackingNumber", tracking)
                        .param("carrier", "UPS")
                        .param("store", "Amazon US")
                        .param("description", "Audífonos Bluetooth")
                        .param("declaredValueUsd", "120.50")
                        .param("weightLb", "1.500")
                        .param("estimatedArrival", "2026-12-20"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/prealerts"));

        PreAlert savedPreAlert = preAlerts.listByUser(client.id()).stream()
                .filter(item -> tracking.equals(item.trackingNumber()))
                .findFirst()
                .orElseThrow();
        mockMvc.perform(get("/prealerts/" + savedPreAlert.id()).session(clientSession))
                .andExpect(status().isOk())
                .andExpect(view().name("prealerts/detail"));
        mockMvc.perform(get("/notifications").session(clientSession))
                .andExpect(status().isOk())
                .andExpect(view().name("notifications/list"));

        // Admin registra peso real, avanza estado y administra tarifas
        MockHttpSession adminSession = login("admin@tuencargo.com", "Admin123*");
        String adminCsrf = extractCsrf(mockMvc.perform(get("/admin/orders").session(adminSession))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(post("/admin/orders/" + orderId + "/weight").session(adminSession)
                        .param("_csrf", adminCsrf)
                        .param("weightLb", "2.5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/orders"));
        mockMvc.perform(post("/admin/orders/" + orderId + "/advance").session(adminSession)
                        .param("_csrf", adminCsrf)
                        .param("note", "Recibido en Miami"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/orders"));
        assertEquals(OrderStatus.EN_BODEGA, orders.get(orderId).status());

        mockMvc.perform(post("/admin/rates").session(adminSession)
                        .param("_csrf", adminCsrf)
                        .param("name", "Tarifa Especial")
                        .param("pricePerLb", "30.000")
                        .param("handlingFee", "16.000")
                        .param("serviceFeePercent", "10")
                        .param("taxPercent", "19"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/rates"));

        List<WarehouseRate> allRates = rates.listAll();
        assertTrue(allRates.size() >= 2);
        WarehouseRate inactiveRate = allRates.stream().filter(r -> !r.active()).findFirst().orElseThrow();
        mockMvc.perform(post("/admin/rates/" + inactiveRate.id() + "/toggle").session(adminSession)
                        .param("_csrf", adminCsrf))
                .andExpect(status().is3xxRedirection());
        WarehouseRate nowInactive = rates.listAll().stream().filter(r -> !r.active()).findFirst().orElseThrow();
        mockMvc.perform(post("/admin/rates/" + nowInactive.id() + "/delete").session(adminSession)
                        .param("_csrf", adminCsrf))
                .andExpect(status().is3xxRedirection());

        // Cancelación de pedido nuevo por el cliente
        MvcResult secondQ = mockMvc.perform(post("/quotations").session(clientSession)
                        .param("_csrf", csrf)
                        .param("url", "https://www.amazon.com/dp/MOCKMVC02"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long secondQuotationId = extractIdFromLocation(secondQ);
        MvcResult secondO = mockMvc.perform(post("/quotations/" + secondQuotationId + "/orders").session(clientSession)
                        .param("_csrf", csrf))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long secondOrderId = extractIdFromLocation(secondO);
        mockMvc.perform(post("/orders/" + secondOrderId + "/cancel").session(clientSession)
                        .param("_csrf", csrf))
                .andExpect(status().is3xxRedirection());
        assertEquals(OrderStatus.CANCELADO, orders.get(secondOrderId).status());
    }

    private Long extractIdFromLocation(MvcResult result) {
        String location = result.getResponse().getRedirectedUrl();
        assertNotNull(location, "Se esperaba una redirección con ID");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    private void registerAndVerify(String email, String password) throws Exception {
        MvcResult regForm = mockMvc.perform(get("/register")).andReturn();
        MockHttpSession session = (MockHttpSession) regForm.getRequest().getSession(true);
        MvcResult registered = mockMvc.perform(post("/register").session(session)
                        .param("_csrf", extractCsrf(regForm))
                        .param("fullName", "Otro Cliente")
                        .param("email", email)
                        .param("password", password)
                        .param("confirmPassword", password))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String link = (String) registered.getFlashMap().get("verificationLink");
        mockMvc.perform(get(link)).andExpect(status().is3xxRedirection());
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult loginPage = mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginPage.getRequest().getSession(true);
        MvcResult result = mockMvc.perform(post("/login").session(session)
                        .param("_csrf", extractCsrf(loginPage))
                        .param("username", email)
                        .param("password", password))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String extractCsrf(MvcResult result) throws Exception {
        String html = result.getResponse().getContentAsString();
        Matcher matcher = CSRF_PATTERN.matcher(html);
        assertTrue(matcher.find(), "No se encontró el token CSRF en la respuesta HTML");
        return matcher.group(1);
    }
}
