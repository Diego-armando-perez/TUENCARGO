package com.tuencargo.infrastructure.config;

import com.tuencargo.application.ports.out.ExchangeRateRepositoryPort;
import com.tuencargo.application.ports.out.PasswordHasherPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.application.ports.out.WarehouseRateRepositoryPort;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.User;
import com.tuencargo.domain.model.WarehouseRate;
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
import java.time.LocalDate;
import java.util.UUID;

/**
 * Seeder: deja listas las cuentas de prueba (ADMIN y USER), la tarifa de bodega activa
 * y una TRM de respaldo inicial en caso de arrancar sin conexion.
 * Es idempotente: si el dato ya existe, no lo duplica ni sobrescribe.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepositoryPort users;
    private final WarehouseRateRepositoryPort rates;
    private final PasswordHasherPort hasher;
    private final JpaOrderNumberSequenceRepository sequences;
    private final ExchangeRateRepositoryPort exchangeRates;
    private final BigDecimal fallbackTrm;
    private final Clock clock;

    public DataSeeder(UserRepositoryPort users, WarehouseRateRepositoryPort rates,
                      PasswordHasherPort hasher, JpaOrderNumberSequenceRepository sequences,
                      ExchangeRateRepositoryPort exchangeRates,
                      @Value("${tuencargo.fx.usd-cop:4100.00}") BigDecimal fallbackTrm,
                      Clock clock) {
        this.users = users;
        this.rates = rates;
        this.hasher = hasher;
        this.sequences = sequences;
        this.exchangeRates = exchangeRates;
        this.fallbackTrm = fallbackTrm;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedUser("Administrador TuEncargo", "admin@tuencargo.com", "Admin123*", Role.ADMIN, null);
        seedUser("Cliente Demo", "cliente@tuencargo.com", "Cliente123*", Role.USER, locker());
        if (rates.findActive().isEmpty()) {
            rates.save(new WarehouseRate(null, "Tarifa Estandar Miami",
                    new BigDecimal("28000.00"), new BigDecimal("15000.00"),
                    new BigDecimal("10.00"), new BigDecimal("19.00"), true));
            log.info("Seeder: tarifa de bodega estandar creada");
        }
        seedOrderNumberSequence();
        seedInitialExchangeRate();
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

    private void seedUser(String fullName, String email, String rawPassword, Role role, String locker) {
        if (users.findByEmail(email).isPresent()) {
            return;
        }
        users.save(User.registered(fullName, email, hasher.hash(rawPassword), role, locker,
                clock.instant()));
        log.info("Seeder: usuario {} creado con rol {}", email, role);
    }

    private String locker() {
        String code = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "TU-" + code + ", 8500 NW 36th St Suite " + code + ", Miami, FL 33166, USA";
    }
}
