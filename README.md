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
| Calidad | JUnit 5, Mockito, JaCoCo (umbral 55 % líneas / 30 % ramas) y CI en GitHub Actions |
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
> y el **seeder** deja listas las cuentas de prueba y la tarifa de bodega activa. No hay pasos
> manuales de configuración.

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

Esto compila, ejecuta las 69 pruebas, valida el esquema con Flyway y Hibernate, y genera el reporte
JaCoCo en `target/site/jacoco/index.html`. La construcción falla si la cobertura baja de 55 % de
líneas o 30 % de ramas. Cobertura actual: 64,2 % de líneas y 43,8 % de ramas.

### Consola H2 (solo perfil `dev`)

- URL: <http://localhost:8080/h2-console>
- JDBC URL: `jdbc:h2:file:./data/tuencargo;AUTO_SERVER=TRUE`
- Usuario: `sa` · Contraseña: *(vacía)*

En el perfil `prod` la consola no se registra.

### Medición de NFR-01 y NFR-02

Con la aplicación en ejecución, en otra terminal:

```powershell
powershell -File scripts/load-smoke.ps1 -BaseUrl http://127.0.0.1:8080 -Users 100
```

Resultado medido el 9 de diciembre de 2026 en desarrollo: lecturas p95 = 12 ms y cotizaciones
p95 = 733 ms con 100 peticiones concurrentes. Es una medición local, con H2 y adaptadores
simulados; en producción es NO VERIFICADO.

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

## 6. Integraciones externas (simuladas y seleccionables)

Cada sistema externo está detrás de un puerto. El adaptador se elige por propiedad, con
`@ConditionalOnProperty`; el valor `mock` activa el adaptador simulado incluido. Para conectar un
proveedor real se registra un bean del mismo puerto y se cambia el valor. Si el valor no tiene
adaptador, la aplicación no arranca.

| Puerto | Propiedad | Valor por defecto | Adaptador simulado | Comportamiento |
| --- | --- | --- | --- | --- |
| `StoreCatalogPort` | `tuencargo.integrations.store` | `mock` | `MockStoreCatalogAdapter` o `JsoupStoreCatalogAdapter` | `mock` genera ofertas deterministas. `scraping` descarga el enlace real y extrae nombre, precio, imagen y peso con Jsoup. |
| `ExchangeRatePort` | `tuencargo.integrations.fx` | `mock` | `MockExchangeRateAdapter` o `DatosAbiertosExchangeRateAdapter` | `mock` usa una TRM fija; `datos-abiertos` consulta la TRM oficial de la Superfinanciera en datos.gov.co. |
| `PaymentGatewayPort` | `tuencargo.integrations.payment` | `mock` | `MockPsePaymentAdapter` | Aprueba el pago salvo que el documento termine en `9`; también atiende reembolsos. |
| `EmailPort` | `tuencargo.integrations.email` | `mock` | `MockEmailAdapter` | Escribe el correo en el log y en el buzón del usuario (tabla `notifications`). |

La TRM que entrega el puerto se guarda en `exchange_rates`. Si la fuente falla, `ExchangeRateService`
usa la última TRM válida como respaldo (FR-05, NFR-05).

Para usar la TRM real en desarrollo:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--tuencargo.integrations.fx=datos-abiertos"
```

El perfil `prod` ya activa `datos-abiertos`. La fuente es el conjunto oficial de la Superfinanciera
en `https://www.datos.gov.co/resource/32sa-8pi3.json`, sin credenciales. Se probó contra la API real
el 10 de diciembre de 2026: devolvió 3486.37 COP/USD.

El catálogo de tiendas tiene un adaptador real con Jsoup. Lee primero JSON-LD (`schema.org/Product`) y
luego selectores CSS de Amazon, eBay y Walmart. Para activarlo:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--tuencargo.integrations.store=scraping"
```

El perfil `prod` ya lo activa. Se configura con `tuencargo.store.user-agent`,
`tuencargo.store.timeout-seconds` y `tuencargo.store.default-weight-lb`. Si la ficha no publica el
peso, se usa ese valor por defecto y se registra un aviso en el log.

Las pruebas del adaptador usan fichas HTML guardadas y un servidor HTTP local. El flujo completo se
probó desde la interfaz el 10 de diciembre de 2026 con una ficha servida por HTTP: mostró el nombre,
US$ 129.99 y 2.400 lb. Contra eBay, Amazon y Walmart en vivo desde esta red, las tiendas responden
403 o agotan el tiempo: **NO VERIFICADO en producción**. Cuando eso pasa, el formulario muestra
"La tienda respondió HTTP 403...". Scraping con navegador (JavaScript), proxies, pasarela PSE y SMTP
reales siguen **NO VERIFICADO**.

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
- El plan de ramas, PRs y calendario está en [`docs/PLAN_PUSH.md`](docs/PLAN_PUSH.md).
