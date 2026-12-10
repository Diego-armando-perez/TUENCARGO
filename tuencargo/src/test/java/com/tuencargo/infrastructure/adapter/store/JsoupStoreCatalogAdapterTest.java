package com.tuencargo.infrastructure.adapter.store;

import com.sun.net.httpserver.HttpServer;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.model.StoreOffer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsoupStoreCatalogAdapterTest {

    private final JsoupStoreCatalogAdapter adapter = new JsoupStoreCatalogAdapter(
            new ObjectMapper(), "TU-Encargo-Test", 5, new BigDecimal("1.0"));

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void leeUnaFichaDeAmazonConJsonLd() {
        StoreOffer offer = adapter.parse(document("amazon-product.html"),
                "https://www.amazon.com/dp/B0EXAMPLE");

        assertEquals("Amazon US", offer.store());
        assertEquals("Audífonos Inalámbricos con Cancelación de Ruido", offer.productName());
        assertEquals(new BigDecimal("129.99"), offer.priceUsd());
        assertEquals(new BigDecimal("2.40"), offer.weightLb());
        assertEquals("https://m.media-amazon.com/images/I/example.jpg", offer.imageUrl());
        assertEquals("https://www.amazon.com/dp/B0EXAMPLE", offer.productUrl());
    }

    @Test
    void leeUnaFichaDeEbayConSelectoresCssYConvierteOnzas() {
        StoreOffer offer = adapter.parse(document("ebay-product.html"),
                "https://www.ebay.com/itm/123456789");

        assertEquals("eBay US", offer.store());
        assertEquals("Bose QuietComfort Headphones", offer.productName());
        assertEquals(new BigDecimal("249.50"), offer.priceUsd());
        assertEquals(new BigDecimal("1.00"), offer.weightLb());
    }

    @Test
    void leeUnaFichaDeWalmartConMetadatos() {
        StoreOffer offer = adapter.parse(document("walmart-product.html"),
                "https://www.walmart.com/ip/12345678");

        assertEquals("Walmart US", offer.store());
        assertEquals("Smart TV 55 Pulgadas 4K", offer.productName());
        assertEquals(new BigDecimal("398.00"), offer.priceUsd());
        assertEquals(new BigDecimal("28.60"), offer.weightLb());
    }

    @Test
    void rechazaUnaMonedaDistintaDeUsd() {
        DomainException error = assertThrows(DomainException.class, () -> adapter.parse(
                document("product-non-usd.html"), "https://tienda.example/producto"));

        assertTrue(error.getMessage().contains("moneda"));
        assertTrue(error.getMessage().contains("EUR"));
    }

    @Test
    void fallaSiLaTiendaNoPublicaPrecio() {
        DomainException error = assertThrows(DomainException.class, () -> adapter.parse(
                document("product-without-price.html"), "https://tienda.example/producto"));

        assertTrue(error.getMessage().contains("precio"));
    }

    @Test
    void usaElPesoPorDefectoSiLaTiendaNoLoPublica() {
        JsoupStoreCatalogAdapter conPesoPorDefecto = new JsoupStoreCatalogAdapter(
                new ObjectMapper(), "TU-Encargo-Test", 5, new BigDecimal("1.5"));

        StoreOffer offer = conPesoPorDefecto.parse(document("product-without-weight.html"),
                "https://tienda.example/producto");

        assertEquals(new BigDecimal("49.99"), offer.priceUsd());
        assertEquals(new BigDecimal("1.50"), offer.weightLb());
    }

    @Test
    void unLinkVacioNoDevuelveOfertas() {
        assertTrue(adapter.findOffers("   ").isEmpty());
    }

    @Test
    void descargaLaFichaRealPorHttpYLaInterpreta() throws IOException {
        String body = resource("amazon-product.html");
        String base = serve(200, body);

        StoreOffer offer = adapter.findOffers(base + "/dp/B0EXAMPLE").get(0);

        assertEquals(new BigDecimal("129.99"), offer.priceUsd());
        assertEquals(new BigDecimal("2.40"), offer.weightLb());
        assertNotNull(offer.imageUrl());
    }

    @Test
    void traduceElBloqueoHttpEnUnMensajeClaro() throws IOException {
        String base = serve(403, "<html><body>Access Denied</body></html>");

        DomainException error = assertThrows(DomainException.class,
                () -> adapter.findOffers(base + "/dp/B0EXAMPLE"));

        assertTrue(error.getMessage().contains("403"));
        assertTrue(error.getMessage().contains("mock"));
    }

    private Document document(String fixture) {
        try {
            return Jsoup.parse(resource(fixture), "https://tienda.example/");
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String resource(String name) throws IOException {
        try (InputStream input = getClass().getResourceAsStream("/fixtures/" + name)) {
            if (input == null) {
                throw new IllegalStateException("No existe el recurso /fixtures/" + name);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String serve(int status, String body) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }
}
