# Plan de commits del Sprint 2

Este documento propone cómo repartir el trabajo del Sprint 2 en ramas y commits.
Los cambios ya están en el árbol local, **sin commit ni push**.
Las ramas existen solo como punteros locales sobre `da38405`; falta que cada dueño revise, ordene y confirme sus commits.

## Reglas

- Una rama `feature/<modulo>` por módulo, creada desde `origin/main` (`da38405`).
- Cada rama va a un Pull Request con un revisor distinto al autor.
- No se cambian fechas ni autores. Cada integrante conserva su identidad en sus commits.
- El orden de dependencias es 1 → 2 → 3 → 4 → 5 → 6 → 7 → 8.
- Antes de abrir el PR: `./mvnw clean verify` debe terminar en `BUILD SUCCESS`.

## Resumen

| # | Rama | Dueño sugerido | Depende de | Cierre |
| --- | --- | --- | --- | --- |
| 1 | `feature/hardening` | Jheyrer Castillo | — | 13 pruebas, `BUILD SUCCESS` |
| 2 | `feature/database` | Keller Guzmán | 1 | 18 pruebas, `BUILD SUCCESS` |
| 3 | `feature/prealert` | Por confirmar | 2 | 28 pruebas, `BUILD SUCCESS` |
| 4 | `feature/verification-weight` | Juan David Gil | 3 | 38 pruebas, `BUILD SUCCESS` |
| 5 | `feature/business-rules` | Diego Pérez | 4 | 44 pruebas, `BUILD SUCCESS` |
| 6 | `feature/integrations` | Juan David Gil | 5 | 69 pruebas, `BUILD SUCCESS` |
| 7 | `feature/testing` | Thomas Rincón | 6 | 69 pruebas, `BUILD SUCCESS` |
| 8 | `feature/docs` | Diego Pérez | 7 | 69 pruebas, `BUILD SUCCESS` |

El conteo de pruebas es acumulado: cada fila suma las pruebas que agregó el módulo.
La cobertura final medida es 64,2 % de líneas y 43,8 % de ramas.
El umbral configurado es 55 % de líneas y 30 % de ramas; NFR-08 pide 70 % y **no se alcanza**.

> Dueños sugeridos según el historial de git y la especialidad de cada módulo.
> Los integrantes que aparecen en el historial son Diego Pérez, Keller Guzmán, Jheyrer Castillo, Juan David Gil y Thomas Rincón.
> El módulo 3 quedó sin dueño confirmado; el equipo debe asignarlo antes de crear los commits.

---

## 1. `feature/hardening` — transacciones y reglas base

**Dueño sugerido:** Jheyrer Castillo
**Objetivo:** cerrar huecos de consistencia antes de tocar la base de datos.

**Archivos**

- `tuencargo/src/main/java/com/tuencargo/application/services/QuotationService.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/OrderService.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/PaymentService.java`
- `tuencargo/src/main/java/com/tuencargo/domain/exception/QuotationExpiredException.java`
- `tuencargo/src/main/java/com/tuencargo/application/ports/out/OrderNumberPort.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/adapter/OrderNumberAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/entity/OrderNumberSequenceEntity.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/repository/JpaOrderNumberSequenceRepository.java`
- `tuencargo/src/main/resources/application.properties`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/config/SecurityConfig.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/config/DataSeeder.java`
- `tuencargo/src/test/java/com/tuencargo/DomainRulesTest.java`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/persistence/adapter/OrderNumberAdapterTest.java`

**Mensajes de commit**

1. `fix(cotizacion): rechazar cotizaciones vencidas sin revertir el estado`
2. `feat(pedidos): numerar con contador diario y bloqueo pesimista`
3. `chore(seguridad): limitar la consola H2 al perfil dev y no registrar contraseñas`

---

## 2. `feature/database` — Flyway y PostgreSQL

**Dueño sugerido:** Keller Guzmán
**Objetivo:** esquema versionado y base de producción configurable.

**Archivos**

- `tuencargo/pom.xml`
- `tuencargo/src/main/resources/application.properties`
- `tuencargo/src/main/resources/application-dev.properties`
- `tuencargo/src/main/resources/application-prod.properties`
- `tuencargo/src/main/resources/db/migration/V1__baseline.sql`
- `tuencargo/src/main/resources/db/migration/V2__foreign_keys.sql`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/entity/NotificationEntity.java`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/persistence/migration/FlywayMigrationTest.java`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/persistence/migration/SchemaValidationTest.java`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/config/ProfileConfigurationTest.java`

**Mensajes de commit**

1. `build(persistencia): agregar Flyway y el controlador de PostgreSQL`
2. `feat(migraciones): crear baseline V1 y claves foráneas V2`
3. `chore(perfiles): separar dev y prod con ddl-auto=validate en producción`

---

## 3. `feature/prealert` — pre-alertas del cliente

**Dueño sugerido:** Por confirmar
**Objetivo:** FR-07 completo, con guía única y notificación.

**Archivos**

- `tuencargo/src/main/java/com/tuencargo/domain/model/PreAlert.java`
- `tuencargo/src/main/java/com/tuencargo/domain/model/PreAlertCarrier.java`
- `tuencargo/src/main/java/com/tuencargo/domain/model/PreAlertStatus.java`
- `tuencargo/src/main/java/com/tuencargo/application/ports/in/PreAlertUseCase.java`
- `tuencargo/src/main/java/com/tuencargo/application/ports/out/PreAlertRepositoryPort.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/PreAlertService.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/adapter/PreAlertPersistenceAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/entity/PreAlertEntity.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/repository/JpaPreAlertRepository.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/web/PreAlertController.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/web/PreAlertForm.java`
- `tuencargo/src/main/resources/db/migration/V3__pre_alerts.sql`
- `tuencargo/src/main/resources/templates/prealerts/`
- `tuencargo/src/main/resources/templates/fragments/layout.html`
- `tuencargo/src/main/resources/templates/index.html`
- `tuencargo/src/test/java/com/tuencargo/domain/model/PreAlertTest.java`
- `tuencargo/src/test/java/com/tuencargo/application/services/PreAlertServiceTest.java`

**Mensajes de commit**

1. `feat(prealertas): modelar la pre-alerta y su repositorio`
2. `feat(prealertas): registrar guías únicas y notificar al cliente`
3. `feat(vistas): agregar listado y detalle de pre-alertas`

---

## 4. `feature/verification-weight` — verificación y peso real

**Dueño sugerido:** Juan David Gil
**Objetivo:** activar la cuenta por enlace y cobrar con el peso real de bodega.

**Archivos**

- `tuencargo/src/main/java/com/tuencargo/application/ports/in/AuthUseCase.java`
- `tuencargo/src/main/java/com/tuencargo/application/ports/out/UserRepositoryPort.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/AuthService.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/OrderService.java`
- `tuencargo/src/main/java/com/tuencargo/domain/model/User.java`
- `tuencargo/src/main/java/com/tuencargo/domain/model/Order.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/entity/UserEntity.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/entity/OrderEntity.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/adapter/UserPersistenceAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/adapter/OrderPersistenceAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/repository/JpaUserRepository.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/security/AuthenticatedUser.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/web/AuthController.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/web/AdminController.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/web/Formats.java`
- `tuencargo/src/main/resources/templates/login.html`
- `tuencargo/src/main/resources/templates/orders/detail.html`
- `tuencargo/src/main/resources/templates/admin/`
- `tuencargo/src/main/resources/db/migration/V4__account_verification_and_actual_weight.sql`
- `tuencargo/src/test/java/com/tuencargo/application/services/AuthServiceTest.java`
- `tuencargo/src/test/java/com/tuencargo/application/services/OrderServiceTest.java`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/web/AdminControllerTest.java`

**Mensajes de commit**

1. `feat(cuentas): verificar el correo con token de un solo uso`
2. `feat(pedidos): registrar peso real y recalcular el total`
3. `feat(admin): exponer peso real y verificación en el panel`

---

## 5. `feature/business-rules` — aduana, reembolsos y ofertas

**Dueño sugerido:** Diego Pérez
**Objetivo:** completar la máquina de estados y el reembolso al cancelar.

**Archivos**

- `tuencargo/src/main/java/com/tuencargo/domain/model/OrderStatus.java`
- `tuencargo/src/main/java/com/tuencargo/domain/model/Order.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/OrderService.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/PaymentService.java`
- `tuencargo/src/main/java/com/tuencargo/application/ports/out/PaymentGatewayPort.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/adapter/payment/MockPsePaymentAdapter.java`
- `tuencargo/src/main/java/db/migration/V5__allow_customs_status.java`
- `tuencargo/src/test/java/com/tuencargo/application/services/OrderServiceTest.java`
- `tuencargo/src/test/java/com/tuencargo/application/services/PaymentServiceTest.java`
- `tuencargo/src/test/java/com/tuencargo/application/services/QuotationServiceTest.java`

**Mensajes de commit**

1. `feat(pedidos): agregar el estado En aduana a la máquina de estados`
2. `feat(pedidos): pedir reembolso antes de cancelar un pedido comprado`
3. `test(cotizacion): comparar ofertas por total y evitar regresiones`

---

## 6. `feature/integrations` — selección por propiedad, TRM real, respaldo y scraping

**Dueño sugerido:** Juan David Gil
**Objetivo:** cada integración detrás de un puerto y una propiedad; TRM real con respaldo y catálogo real con Jsoup.

**Archivos**

- `tuencargo/src/main/java/com/tuencargo/infrastructure/adapter/store/MockStoreCatalogAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/adapter/store/JsoupStoreCatalogAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/adapter/fx/MockExchangeRateAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/adapter/fx/DatosAbiertosExchangeRateAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/adapter/payment/MockPsePaymentAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/adapter/email/MockEmailAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/application/ports/in/ExchangeRateUseCase.java`
- `tuencargo/src/main/java/com/tuencargo/application/ports/out/ExchangeRateRepositoryPort.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/ExchangeRateService.java`
- `tuencargo/src/main/java/com/tuencargo/application/services/QuotationService.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/adapter/ExchangeRatePersistenceAdapter.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/entity/ExchangeRateEntity.java`
- `tuencargo/src/main/java/com/tuencargo/infrastructure/persistence/repository/JpaExchangeRateRepository.java`
- `tuencargo/src/main/resources/db/migration/V6__exchange_rate_fallback.sql`
- `tuencargo/src/main/resources/application.properties`
- `tuencargo/src/main/resources/application-prod.properties`
- `tuencargo/src/test/java/com/tuencargo/application/services/ExchangeRateServiceTest.java`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/adapter/fx/DatosAbiertosExchangeRateAdapterTest.java`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/adapter/store/JsoupStoreCatalogAdapterTest.java`
- `tuencargo/src/test/resources/fixtures/amazon-product.html`
- `tuencargo/src/test/resources/fixtures/ebay-product.html`
- `tuencargo/src/test/resources/fixtures/walmart-product.html`
- `tuencargo/src/test/resources/fixtures/product-non-usd.html`
- `tuencargo/src/test/resources/fixtures/product-without-price.html`
- `tuencargo/src/test/resources/fixtures/product-without-weight.html`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/config/IntegrationSelectionTest.java`

**Mensajes de commit**

1. `feat(integraciones): elegir cada adaptador por propiedad`
2. `feat(trm): consultar la TRM oficial de datos.gov.co`
3. `feat(scraping): leer nombre, precio y peso del HTML con Jsoup`
3. `test(trm): cubrir la API real, los errores y el respaldo`

---

## 7. `feature/testing` — JaCoCo, perfil de prueba y CI

**Dueño sugerido:** Thomas Rincón
**Objetivo:** medición de cobertura, pruebas aisladas y tubería de integración continua.

**Archivos**

- `tuencargo/pom.xml`
- `tuencargo/src/test/resources/application.properties`
- `.github/workflows/ci.yml`
- `tuencargo/scripts/load-smoke.ps1`
- `tuencargo/src/test/java/com/tuencargo/infrastructure/persistence/adapter/OrderPersistenceAdapterTest.java`

**Mensajes de commit**

1. `build(pruebas): agregar JaCoCo con umbral de cobertura`
2. `test(persistencia): aislar la base de prueba en H2 en memoria`
3. `ci: compilar y verificar en GitHub Actions`

---

## 8. `feature/docs` — documentación del Sprint 2

**Dueño sugerido:** Diego Pérez
**Objetivo:** dejar el README y el estudio alineados con el código.

**Archivos**

- `README.md`
- `docs/ESTUDIO_SUSTENTACION.md`
- `docs/PLAN_COMMITS_SPRINT2.md`

**Mensajes de commit**

1. `docs(readme): documentar perfiles, integraciones y comandos de verificación`
2. `docs(estudio): actualizar el estado del Sprint 2 y las mediciones`
3. `docs(plan): registrar el plan de ramas y commits del Sprint 2`

---

## Verificación final

```bash
cd tuencargo
./mvnw clean verify
```

En PowerShell: `.\mvnw.cmd clean verify`.

Resultado esperado y ya medido: **69 pruebas**, cobertura 64,2 % de líneas y 43,8 % de ramas,
`BUILD SUCCESS`.

## Pendientes que no bloquean los commits

- HTTPS/TLS (defecto 13).
- Límite de intentos de login (defecto 15).
- Botón de copiar en HTTP remoto (defecto 16).
- Vistas que reciben dominio en vez de DTO (defecto 17).
- Correo real: el adaptador simulado escribe en el log y en el buzón (defecto 18).
- NFR-08: la cobertura no llega al 70 %.
- Integraciones reales pendientes: scraping en tiendas que bloquean, PSE y SMTP. PostgreSQL real: **NO VERIFICADO**. La TRM real ya se probó contra datos.gov.co el 10/12/2026 (3486.37) y el scraping con Jsoup se probó con HTML servido por HTTP.
