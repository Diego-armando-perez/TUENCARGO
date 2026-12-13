package com.tuencargo.infrastructure.config;

import com.tuencargo.application.ports.out.ExchangeRateRepositoryPort;
import com.tuencargo.application.ports.out.NotificationRepositoryPort;
import com.tuencargo.application.ports.out.OrderRepositoryPort;
import com.tuencargo.application.ports.out.PasswordHasherPort;
import com.tuencargo.application.ports.out.PreAlertRepositoryPort;
import com.tuencargo.application.ports.out.QuotationRepositoryPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.application.ports.out.WarehouseRateRepositoryPort;
import com.tuencargo.domain.model.MoneyBreakdown;
import com.tuencargo.domain.model.Notification;
import com.tuencargo.domain.model.Order;
import com.tuencargo.domain.model.OrderStatus;
import com.tuencargo.domain.model.PreAlert;
import com.tuencargo.domain.model.PreAlertCarrier;
import com.tuencargo.domain.model.Quotation;
import com.tuencargo.domain.model.QuotationStatus;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.StoreOffer;
import com.tuencargo.domain.model.User;
import com.tuencargo.domain.model.WarehouseRate;
import com.tuencargo.domain.service.QuotationCalculator;
import com.tuencargo.infrastructure.persistence.entity.OrderNumberSequenceEntity;
import com.tuencargo.infrastructure.persistence.repository.JpaOrderNumberSequenceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Seeder idempotente: deja listas las cuentas de prueba (ADMIN y USER), tarifas de bodega,
 * una TRM de respaldo inicial y un conjunto realista de cotizaciones, pedidos en distintas etapas
 * y pre-alertas para ejercitar casos borde durante la demostración.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepositoryPort users;
    private final WarehouseRateRepositoryPort rates;
    private final QuotationRepositoryPort quotations;
    private final OrderRepositoryPort orders;
    private final PreAlertRepositoryPort preAlerts;
    private final NotificationRepositoryPort notifications;
    private final PasswordHasherPort hasher;
    private final JpaOrderNumberSequenceRepository sequences;
    private final ExchangeRateRepositoryPort exchangeRates;
    private final BigDecimal fallbackTrm;
    private final Clock clock;

    public DataSeeder(UserRepositoryPort users, WarehouseRateRepositoryPort rates,
                      QuotationRepositoryPort quotations, OrderRepositoryPort orders,
                      PreAlertRepositoryPort preAlerts, NotificationRepositoryPort notifications,
                      PasswordHasherPort hasher, JpaOrderNumberSequenceRepository sequences,
                      ExchangeRateRepositoryPort exchangeRates,
                      @Value("${tuencargo.fx.usd-cop:4100.00}") BigDecimal fallbackTrm,
                      Clock clock) {
        this.users = users;
        this.rates = rates;
        this.quotations = quotations;
        this.orders = orders;
        this.preAlerts = preAlerts;
        this.notifications = notifications;
        this.hasher = hasher;
        this.sequences = sequences;
        this.exchangeRates = exchangeRates;
        this.fallbackTrm = fallbackTrm;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedUser("Administrador TuEncargo", "admin@tuencargo.com", "Admin123*", Role.ADMIN, null);
        User demoClient = seedUser("Cliente Demo", "cliente@tuencargo.com", "Cliente123*",
                Role.USER, locker());
        WarehouseRate activeRate = seedRates();
        seedOrderNumberSequence();
        seedInitialExchangeRate();
        seedDemoScenario(demoClient, activeRate);
    }

    private WarehouseRate seedRates() {
        if (rates.findAll().isEmpty()) {
            WarehouseRate standard = rates.save(new WarehouseRate(null, "Tarifa Estandar Miami",
                    new BigDecimal("28000.00"), new BigDecimal("15000.00"),
                    new BigDecimal("10.00"), new BigDecimal("19.00"), true));
            rates.save(new WarehouseRate(null, "Tarifa Promocional 2025",
                    new BigDecimal("25000.00"), new BigDecimal("12000.00"),
                    new BigDecimal("8.00"), new BigDecimal("19.00"), false));
            log.info("Seeder: tarifas de bodega iniciales creadas (estandar activa y promocional inactiva)");
            return standard;
        }
        return rates.findActive().stream().findFirst().orElseGet(() -> {
            WarehouseRate standard = rates.save(new WarehouseRate(null, "Tarifa Estandar Miami",
                    new BigDecimal("28000.00"), new BigDecimal("15000.00"),
                    new BigDecimal("10.00"), new BigDecimal("19.00"), true));
            log.info("Seeder: tarifa de bodega estandar creada");
            return standard;
        });
    }

    private void seedDemoScenario(User client, WarehouseRate rate) {
        Instant now = clock.instant();
        BigDecimal trm = fallbackTrm != null && fallbackTrm.signum() > 0
                ? fallbackTrm : new BigDecimal("4100.00");

        if (quotations.findByUserId(client.id()).isEmpty()
                && orders.findByUserId(client.id()).isEmpty()) {
            // 1. Cotización vigente lista para comparar o confirmar
            saveQuotation(client.id(), rate, trm,
                    new StoreOffer("Amazon US", "Audifonos Sony WH-1000XM5",
                            "https://www.amazon.com/dp/B09XS7JWHH", null,
                            new BigDecimal("199.99"), new BigDecimal("1.5")),
                    now.minus(Duration.ofHours(2)), now.plus(Duration.ofHours(22)),
                    QuotationStatus.VIGENTE);

            // 2. Cotización vencida (caso borde: vigencia de 24 h agotada)
            saveQuotation(client.id(), rate, trm,
                    new StoreOffer("Walmart US", "Reloj Deportivo Garmin Forerunner",
                            "https://www.walmart.com/ip/garmin-forerunner", null,
                            new BigDecimal("179.00"), new BigDecimal("0.9")),
                    now.minus(Duration.ofHours(30)), now.minus(Duration.ofHours(6)),
                    QuotationStatus.VENCIDA);

            // 3. Pedido PENDIENTE_PAGO (listo para probar pago aprobado o rechazado)
            Quotation qPending = saveQuotation(client.id(), rate, trm,
                    new StoreOffer("Amazon US", "Teclado Mecanico Keychron K2",
                            "https://www.amazon.com/dp/B07QBPCGYP", null,
                            new BigDecimal("89.99"), new BigDecimal("2.2")),
                    now.minus(Duration.ofHours(5)), now.plus(Duration.ofHours(19)),
                    QuotationStatus.CONSUMIDA);
            orders.save(Order.fromQuotation(qPending, client.id(), client.email(),
                    "TC-DEMO-0001", now.minus(Duration.ofHours(4))));

            // 4. Pedido COMPRADO sin peso real (caso borde: bloquea avance a bodega hasta pesar)
            Quotation qBought = saveQuotation(client.id(), rate, trm,
                    new StoreOffer("Amazon US", "Kindle Paperwhite 16GB",
                            "https://www.amazon.com/dp/B09TMN58KL", null,
                            new BigDecimal("149.99"), new BigDecimal("0.8")),
                    now.minus(Duration.ofHours(10)), now.plus(Duration.ofHours(14)),
                    QuotationStatus.CONSUMIDA);
            Order bought = Order.fromQuotation(qBought, client.id(), client.email(),
                            "TC-DEMO-0002", now.minus(Duration.ofHours(9)))
                    .changeStatus(OrderStatus.COMPRADO,
                            "Pago aprobado con PSE (ref. PSE-DEMO0002)",
                            now.minus(Duration.ofHours(8)));
            orders.save(bought);

            // 5. Pedido EN_TRANSITO con peso real registrado (listo para En aduana -> Entregado)
            StoreOffer mouseOffer = new StoreOffer("Amazon US", "Mouse Logitech MX Master 3S",
                    "https://www.amazon.com/dp/B09HM94VDS", null,
                    new BigDecimal("99.99"), new BigDecimal("1.2"));
            Quotation qTransit = saveQuotation(client.id(), rate, trm, mouseOffer,
                    now.minus(Duration.ofDays(3)), now.minus(Duration.ofDays(2)),
                    QuotationStatus.CONSUMIDA);
            BigDecimal actualMouseWeight = new BigDecimal("1.500");
            MoneyBreakdown mouseRecalc = QuotationCalculator.calculate(
                    new StoreOffer(mouseOffer.store(), mouseOffer.productName(),
                            mouseOffer.productUrl(), null, mouseOffer.priceUsd(), actualMouseWeight),
                    rate, trm);
            Order transit = Order.fromQuotation(qTransit, client.id(), client.email(),
                            "TC-DEMO-0003", now.minus(Duration.ofDays(3)))
                    .changeStatus(OrderStatus.COMPRADO,
                            "Pago aprobado con PSE (ref. PSE-DEMO0003)",
                            now.minus(Duration.ofHours(70)))
                    .registerActualWeight(actualMouseWeight, mouseRecalc,
                            now.minus(Duration.ofHours(48)))
                    .changeStatus(OrderStatus.EN_BODEGA,
                            "Recibido y verificado en bodega Miami",
                            now.minus(Duration.ofHours(47)))
                    .changeStatus(OrderStatus.EN_TRANSITO,
                            "Despachado en vuelo consolidado hacia Colombia",
                            now.minus(Duration.ofHours(20)));
            orders.save(transit);

            // 6. Pedido ENTREGADO (estado terminal con historial completo incluyendo En aduana)
            StoreOffer hubOffer = new StoreOffer("eBay US", "Hub USB-C Anker 7-en-1",
                    "https://www.ebay.com/itm/anker-hub-usbc", null,
                    new BigDecimal("39.99"), new BigDecimal("0.6"));
            Quotation qDelivered = saveQuotation(client.id(), rate, trm, hubOffer,
                    now.minus(Duration.ofDays(7)), now.minus(Duration.ofDays(6)),
                    QuotationStatus.CONSUMIDA);
            BigDecimal actualHubWeight = new BigDecimal("0.600");
            MoneyBreakdown hubRecalc = QuotationCalculator.calculate(
                    new StoreOffer(hubOffer.store(), hubOffer.productName(),
                            hubOffer.productUrl(), null, hubOffer.priceUsd(), actualHubWeight),
                    rate, trm);
            Order delivered = Order.fromQuotation(qDelivered, client.id(), client.email(),
                            "TC-DEMO-0004", now.minus(Duration.ofDays(7)))
                    .changeStatus(OrderStatus.COMPRADO,
                            "Pago aprobado con Tarjeta (ref. PSE-DEMO0004)",
                            now.minus(Duration.ofDays(7)).plus(Duration.ofHours(1)))
                    .registerActualWeight(actualHubWeight, hubRecalc,
                            now.minus(Duration.ofDays(5)))
                    .changeStatus(OrderStatus.EN_BODEGA,
                            "Recibido en bodega Miami",
                            now.minus(Duration.ofDays(5)).plus(Duration.ofHours(1)))
                    .changeStatus(OrderStatus.EN_TRANSITO,
                            "En vuelo hacia Bogota",
                            now.minus(Duration.ofDays(3)))
                    .changeStatus(OrderStatus.EN_ADUANA,
                            "En proceso de nacionalizacion DIAN",
                            now.minus(Duration.ofDays(2)))
                    .changeStatus(OrderStatus.ENTREGADO,
                            "Entregado al cliente en destino final",
                            now.minus(Duration.ofDays(1)));
            orders.save(delivered);
            log.info("Seeder: cotizaciones y pedidos de demostracion precargados");
        }

        if (preAlerts.findByUserId(client.id()).isEmpty()) {
            preAlerts.save(PreAlert.create(client.id(), "1Z999AA10123456784", PreAlertCarrier.UPS,
                    "Amazon US", "Cargador GaN Anker 65W", new BigDecimal("45.00"),
                    new BigDecimal("0.500"), LocalDate.now(clock.withZone(ZoneOffset.UTC)).plusDays(4),
                    now.minus(Duration.ofHours(6))));
            log.info("Seeder: pre-alerta de demostracion creada");
        }

        if (notifications.findByUserId(client.id()).isEmpty()) {
            notifications.save(new Notification(null, client.id(), client.email(),
                    "Bienvenido a TuEncargo",
                    "Tu casillero en Miami esta listo: " + client.lockerAddress(),
                    "CUENTA", now.minus(Duration.ofDays(7))));
        }
    }

    private Quotation saveQuotation(Long userId, WarehouseRate rate, BigDecimal trm,
                                    StoreOffer offer, Instant createdAt, Instant expiresAt,
                                    QuotationStatus status) {
        MoneyBreakdown breakdown = QuotationCalculator.calculate(offer, rate, trm);
        Quotation quotation = Quotation.create(userId, offer, trm, rate.id(), breakdown,
                createdAt, expiresAt).withStatus(status);
        return quotations.save(quotation);
    }

    private void seedInitialExchangeRate() {
        if (exchangeRates.lastRate().isPresent()) {
            return;
        }
        if (fallbackTrm != null && fallbackTrm.signum() > 0) {
            exchangeRates.save(fallbackTrm, clock.instant());
            log.info("Seeder: TRM de respaldo inicial registrada ({} COP/USD)", fallbackTrm);
        }
    }

    private void seedOrderNumberSequence() {
        if (sequences.findById(1L).isPresent()) {
            return;
        }
        OrderNumberSequenceEntity sequence = new OrderNumberSequenceEntity();
        sequence.id = 1L;
        sequence.sequenceDate = LocalDate.of(1970, 1, 1);
        sequence.lastValue = 0;
        sequences.save(sequence);
        log.info("Seeder: contador diario de pedidos inicializado");
    }

    private User seedUser(String fullName, String email, String rawPassword, Role role, String locker) {
        return users.findByEmail(email).orElseGet(() -> {
            User saved = users.save(User.registered(fullName, email, hasher.hash(rawPassword),
                    role, locker, clock.instant()));
            log.info("Seeder: usuario {} creado con rol {}", email, role);
            return saved;
        });
    }

    private String locker() {
        String code = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "TU-" + code + ", 8500 NW 36th St Suite " + code + ", Miami, FL 33166, USA";
    }
}
