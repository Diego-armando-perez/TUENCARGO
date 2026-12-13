# TuEncargo — MVP (Incremento 1 + Sprint 2)

TuEncargo es un intermediario de compras internacionales: cotiza el costo total puesto en
Colombia desde el link de un producto, compara precios entre tiendas, cobra con medios de pago
locales (PSE simulado), administra el casillero de Miami y hace seguimiento del pedido por etapas.

Proyecto del curso **Ingeniería de Software 1** — Universidad Nacional de Colombia.

## 1. Stack

| Elemento | Tecnología |
| --- | --- |
| Lenguaje / runtime | Java 21 |
| Framework | Spring Boot 4 (MVC + Security + Data JPA) |
| Vistas | Thymeleaf (SSR) + CSS responsive propio |
| Base de datos | H2 en archivo en `dev` · PostgreSQL en `prod` |
| Migraciones | Flyway (`V1`–`V6`) |
| Contraseñas | BCrypt |
| Build | Maven Wrapper (`mvnw`) |
| Calidad | JUnit 5, Mockito, MockMvc, JaCoCo (umbral 80 % líneas / 70 % ramas) y CI en GitHub Actions |
| Arquitectura | Hexagonal (puertos y adaptadores) |

## 2. Prerrequisitos

- **JDK 21** instalado y `JAVA_HOME` apuntando a esa instalación.
- No se necesita Maven ni base de datos externa: el wrapper y H2 se resuelven solos.
- Puertos libres: `8080` (aplicación).

## 3. Ejecución en un solo comando

```bash
git clone https://github.com/Diego-armando-perez/TUENCARGO.git
cd TUENCARGO/tuencargo
./mvnw spring-boot:run
```

En Windows (PowerShell):

```powershell
cd TUENCARGO\tuencargo
.\mvnw.cmd spring-boot:run
```

Luego abre <http://localhost:8080>.

> La base H2 se crea automáticamente en `tuencargo/data/`, Flyway aplica las migraciones `V1`–`V6`
> y el **seeder** deja listas las cuentas de prueba, 2 tarifas de bodega (activa e inactiva),
> cotizaciones (vigente y vencida), 4 pedidos en distintas etapas (`PENDIENTE_PAGO`, `COMPRADO`
> sin peso real, `EN_TRANSITO` y `ENTREGADO`) y una pre-alerta de ejemplo. No hay pasos manuales
> de configuración.

### Perfiles

| Perfil | Base de datos | Esquema | Consola H2 | Enlace de verificación |
| --- | --- | --- | --- | --- |
| `dev` (por defecto) | H2 en archivo | Flyway | Habilitada | Se muestra en el login |
| `prod` | PostgreSQL | Flyway + `ddl-auto=validate` | Deshabilitada | Solo por correo |

Producción se activa con `SPRING_PROFILES_ACTIVE=prod` y las variables `DB_HOST`, `DB_PORT`,
`DB_NAME`, `DB_USER`, `DB_PASSWORD` y `APP_BASE_URL`. Nada de eso se probó contra un PostgreSQL
real: es **NO VERIFICADO**.

### Pruebas automatizadas

```bash
./mvnw clean verify
```

Esto compila, ejecuta todas las pruebas automatizadas (dominio, servicios, persistencia, migraciones, seguridad RBAC y MockMvc), valida el esquema con Flyway y Hibernate, y genera el reporte
JaCoCo en `target/site/jacoco/index.html`. La construcción falla si la cobertura baja de 80 % de
líneas o 70 % de ramas.

### Consola H2 (solo perfil `dev`)

- URL: <http://localhost:8080/h2-console>
- JDBC URL: `jdbc:h2:file:./data/tuencargo;AUTO_SERVER=TRUE`
- Usuario: `sa` · Contraseña: *(vacía)*

En el perfil `prod` la consola no se registra.

### Medición de NFR-01 y NFR-02

Con la aplicación en ejecución, en otra terminal:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/load-smoke.ps1 -BaseUrl http://127.0.0.1:8080 -Users 100
```

Resultado medido el 11 de diciembre de 2026 en desarrollo (con TRM real cacheada de la
Superfinanciera): lecturas `p95 = 12 ms` (`max = 16 ms`) y cotizaciones `p95 = 3.014 ms`
(`max = 3.032 ms`) con 100 peticiones concurrentes. Es una medición local con H2; en producción con
PostgreSQL sigue siendo NO VERIFICADO.

## 4. Cuentas preconfiguradas

| Rol | Correo | Contraseña |
| --- | --- | --- |
| ADMIN | `admin@tuencargo.com` | `Admin123*` |
| USER | `cliente@tuencargo.com` | `Cliente123*` |

Cualquier persona puede crear una cuenta nueva desde `/register`; se le asigna automáticamente una
dirección de casillero en Miami.

## 5. Flujo de demostración (5 minutos)

1. **Registro**: crea una cuenta nueva en `/register`. En `dev` el login muestra el enlace de
   verificación; ábrelo para activar la cuenta. Sin verificarla, el login se rechaza.
2. **Login** con la cuenta USER (las cuentas del seeder ya están verificadas).
3. **Cotizar**: pega un link, por ejemplo `https://www.amazon.com/dp/B0C123ABC`, y observa el
   desglose (producto, flete por libra, manejo, servicio, impuestos, total COP).
4. **Comparar precios**: el sistema muestra la misma referencia en tres tiendas ordenada de menor a
   mayor costo total y resalta la más económica.
5. **Confirmar pedido**: el pedido queda en `Pendiente de pago` y notifica al buzón.
6. **Pagar** con PSE usando el documento `1020304050` → pago aprobado, estado `Comprado`.
   Repite con un documento terminado en `9` (por ejemplo `1020304059`) para ver el rechazo.
7. **Pre-alertas**: en el menú *Pre-alertas* registra una guía con transportadora y descripción.
   La guía queda en mayúsculas, es única por usuario y la pre-alerta nace `Pendiente`.
8. **ADMIN → Pedidos**: registra el peso real en bodega y luego avanza el estado a
   `Recibido en bodega` → `En tránsito` → `En aduana` → `Entregado`. Cada cambio dispara una
   notificación. Si intentas avanzar a `Recibido en bodega` sin peso real, el sistema lo impide.
9. **Cancelación**: un pedido en `Comprado` se puede cancelar; se pide el reembolso a la pasarela y,
   si lo rechaza, la cancelación no se aplica.
10. **ADMIN → Tarifas de bodega**: crea una tarifa nueva y verifica que la anterior se desactiva y
    que las siguientes cotizaciones usan la nueva tarifa.

## 6. Integraciones externas (seleccionables por propiedad)

Cada sistema externo está detrás de un puerto. El adaptador se elige por propiedad, con
`@ConditionalOnProperty`. La TRM usa por defecto la API oficial real de la Superintendencia
Financiera (`real`), mientras que tiendas, pagos y correo usan adaptadores simulados (`mock`).
Para cambiar de proveedor basta con registrar un bean del mismo puerto y cambiar la propiedad.
Si el valor no tiene adaptador, la aplicación no arranca.

| Puerto | Propiedad | Valor por defecto | Adaptador activo | Comportamiento |
| --- | --- | --- | --- | --- |
| `StoreCatalogPort` | `tuencargo.integrations.store` | `mock` | `MockStoreCatalogAdapter` | Genera ofertas deterministas en Amazon US, Walmart US y eBay US a partir del link. |
| `ExchangeRatePort` | `tuencargo.integrations.fx` | `real` | `SfcExchangeRateAdapter` | Consulta la TRM oficial vigente en Datos Abiertos (Superintendencia Financiera) con timeout y caché en memoria; con `mock` usa `MockExchangeRateAdapter` (`tuencargo.fx.usd-cop`). |
| `PaymentGatewayPort` | `tuencargo.integrations.payment` | `mock` | `MockPsePaymentAdapter` | Aprueba el pago salvo que el documento termine en `9`; también atiende reembolsos. |
| `EmailPort` | `tuencargo.integrations.email` | `mock` | `MockEmailAdapter` | Escribe el correo en el log y en el buzón del usuario (tabla `notifications`). |

La TRM que entrega el puerto se guarda en `exchange_rates`. Si la fuente externa falla o agota el
tiempo de espera, `ExchangeRateService` usa la última TRM válida como respaldo (FR-05, NFR-05).
El seeder registra una TRM inicial de respaldo si la tabla está vacía para evitar fallos en el
primer arranque sin conexión.

Las integraciones de scraping, PSE y SMTP reales siguen siendo **NO VERIFICADO**.

## 7. Arquitectura

```
com.tuencargo
├── domain
│   ├── model          Entidades y value objects (User, Quotation, Order, WarehouseRate…)
│   ├── service        Reglas de negocio puras (QuotationCalculator)
│   └── exception      DomainException / NotFoundException
├── application
│   ├── ports.in       Casos de uso (AuthUseCase, QuotationUseCase, PaymentUseCase…)
│   ├── ports.out      Puertos hacia persistencia y sistemas externos
│   └── services       Implementación de los casos de uso
└── infrastructure
    ├── web            Controladores MVC, advice global y utilidades de formato
    ├── persistence    Entidades JPA, repositorios Spring Data y adaptadores
    ├── adapter        Adaptadores simulados (tiendas, TRM, pago, correo)
    ├── security       Principal autenticado y UserDetailsService
    └── config         Seguridad (RBAC), beans y seeder
```

Regla de dependencias: `infrastructure → application → domain`. El dominio no conoce Spring, JPA ni
HTTP; las reglas de negocio (cálculo de la cotización y máquina de estados del pedido) se prueban
sin levantar el contexto.

## 8. Seguridad (NFR)

- Autenticación por formulario con `UserDetailsService` propio.
- Contraseñas almacenadas con **BCrypt** (nunca en texto plano).
- **Verificación de cuenta**: el registro crea un token de un solo uso (32 bytes, guardado solo
  como hash SHA-256, TTL 24 h). Sin verificar, el login se rechaza. En `prod` el enlace viaja solo
  por correo; en `dev` se muestra en el login para poder probar sin SMTP.
- **RBAC**: `/admin/**` requiere `ROLE_ADMIN`; el resto exige autenticación.
- **CSRF** activo en todos los formularios (token oculto en cada `th:action`).
- Aislamiento por usuario: un cliente no puede abrir cotizaciones ni pedidos de otro (404).
- La consola H2 solo se registra en el perfil `dev`.

## 9. Workflow Git

- Una rama `feature/*` por módulo, un Pull Request por rama y un revisor distinto al autor.
- Commits con la identidad de cada integrante; sin `--amend` de commits ajenos ni cambios de fecha.

## 10. Declaración de uso de asistentes de IA (AI Assistants Usage Disclosure)

En cumplimiento de la política del curso, el equipo declara el uso de asistentes de IA durante el desarrollo y la documentación del proyecto. Todos los integrantes revisaron, probaron y pueden explicar el código resultante en la sustentación individual.

| Herramienta de IA | Módulos / Capas donde se usó | Propósito | Cómo se revisó y validó la salida |
| --- | --- | --- | --- |
| Claude (Anthropic) | Documentación técnica (`v3.0`), diagramas UML y revisión arquitectónica | Redacción técnica contrastada contra el repositorio y generación de diagramas UML | Revisión manual del equipo contra el código fuente; las cifras sin evidencia se verificaron antes de incluirlas |
| Gemini / Antigravity (Google) | Adaptador real de TRM (`SfcExchangeRateAdapter`), pruebas unitarias/integración/`MockMvc`, configuración JaCoCo y `DataSeeder` | Apoyo en implementación del adaptador HTTP con caché/fallback, ampliación de pruebas y verificación de cobertura | Compilación y ejecución de `./mvnw clean verify` (89 pruebas en verde), inspección de `target/site/jacoco`, prueba en vivo contra la Superfinanciera y prueba de carga `load-smoke.ps1` |
