# Suite automatizada de PetShop

## Objetivo

Ampliar la cobertura del backend en carrito y compras. La suite original ya verifica el catálogo, el registro, el login y un flujo completo de compra. Las pruebas nuevas profundizan en el cálculo de importes, el manejo de cantidades y la consistencia de los datos cuando el checkout falla.

## Cómo se probaron las funcionalidades

- **JUnit 5** ejecuta los métodos marcados con `@Test` y prepara datos antes de cada caso con `@BeforeEach`.
- **Mockito** crea repositorios simulados. Con `when` se prepara su respuesta y con `verify` se comprueba si el servicio pidió guardar o consultar datos.
- **Una prueba unitaria** ejecuta una operación del servicio con sus dependencias controladas. Permite comprobar reglas de negocio con datos pequeños y sin levantar Spring.
- **Una prueba de integración** ejecuta varios componentes juntos. `MockMvc` envía una solicitud simulada a Spring MVC y permite revisar el estado HTTP y el JSON. Las pruebas nuevas de integración cargan Spring Boot, sus filtros de seguridad, los servicios y los repositorios JPA con H2.
- Cada caso sigue la estructura **Arrange, Act, Assert**. Primero se preparan los datos, después se ejecuta la operación y por último se comprueban los resultados e interacciones relevantes.

La integración usa una base H2 en memoria propia, `compras_api_test`, con el perfil `test`. Los casos con datos usan compradores distintos. El historial revierte sus datos al finalizar la prueba. El caso de stock deja que el checkout abra y cierre su propia transacción para consultar después el estado persistido. En los casos autenticados, `user()` provee la identidad de prueba en la solicitud y la configuración real de Spring Security aplica las reglas de acceso.

## Casos nuevos

### CompraServiceTest

| Prueba | Qué verifica |
|---|---|
| `calculaTotalDeDosProductosYDescuentaHastaElUltimoDisponible` | Calcula subtotales y total con decimales, acepta una cantidad igual al stock, guarda la compra y los productos y vacía el carrito. |
| `rechazaCheckoutSinUsuarioAntesDeConsultarRepositorios` | Rechaza un identificador nulo sin acceder a ningún repositorio. |
| `rechazaCheckoutCuandoElUsuarioNoTieneCarrito` | Informa que falta el carrito y evita escrituras y consultas de productos. |
| `rechazaCheckoutConCarritoVacioSinConsultarProductos` | Lanza la excepción de carrito vacío y evita continuar con la compra. |
| `rechazaCheckoutSiLaCantidadGuardadaEsCero` | Revalida una cantidad guardada inválida y conserva el stock y el ítem. |
| `rechazaCheckoutSiElProductoYaNoEstaDisponible` | Revalida la disponibilidad al comprar y evita descontar stock. |
| `rechazaCheckoutSiNoSeEncuentraUnProductoDelCarrito` | Informa qué producto falta y conserva el ítem del carrito. |
| `informaCuandoLaCompraConsultadaNoExiste` | Busca por el identificador solicitado e informa que la compra no existe. |

### CarritoServiceOperacionesTest

| Prueba | Qué verifica |
|---|---|
| `sumarProductoReutilizaElItemExistenteYRecalculaElTotal` | Suma la cantidad al ítem existente, recalcula el importe y mantiene el stock. |
| `actualizarCantidadReemplazaLaAnteriorYAdmiteTodoElStock` | Reemplaza la cantidad, admite el límite disponible y mantiene el stock. |
| `eliminarItemInexistenteEnElCarritoNoModificaElContenido` | Busca el ítem dentro del carrito y rechaza la eliminación si no lo encuentra. |
| `eliminaSoloElItemPedido` | Conserva el otro ítem y recalcula el total. |
| `vaciaElCarritoYDevuelveTotalCero` | Guarda el carrito vacío con total cero y evita acceder a repositorios innecesarios. |

### CompraApiIntegrationTest

| Prueba | Qué verifica |
|---|---|
| `revierteElDescuentoDeStockSiUnSegundoItemHaceFallarElCheckout` | Con tres unidades en stock y dos ítems de dos unidades cada uno, el primer descuento deja una unidad en la transacción. El segundo ítem provoca un 400. Al terminar, H2 conserva las tres unidades y ambos ítems, sin compra registrada. |
| `listaLasComprasDeDistintosUsuariosDeLaMasRecienteALaMasAntigua` | El listado sin filtro devuelve compras de ambos usuarios en orden descendente por fecha. |
| `requiereAutenticacionAntesDeIniciarCheckout` | Una solicitud anónima al checkout recibe HTTP 401. |
| `actualizarCantidadConJsonIncompletoDevuelveErrorDeFormato` | Un cuerpo JSON mal formado recibe HTTP 400 con el estado, la ruta y un mensaje de formato. |

## Ejecución

Desde la raíz del proyecto, con Java 17 y el Maven Wrapper del repositorio.

```powershell
# Suite completa, con compilación desde cero
.\mvnw.cmd clean test

# Solo las pruebas agregadas
.\mvnw.cmd '-Dtest=CarritoServiceOperacionesTest,CompraServiceTest,CompraApiIntegrationTest' test
```

En Linux o macOS, usá `./mvnw` en lugar de `.\mvnw.cmd`. Maven escribe el detalle por clase en `target/surefire-reports`.

## Resultados

La ejecución de referencia registró 21 pruebas aprobadas en cuatro clases, incluidas las ejecuciones de un caso parametrizado. La mejora incorpora 17 pruebas en tres clases, con 13 unitarias y 4 de integración.

| Ejecución | Aprobadas | Fallidas | Errores | Omitidas |
|---|---:|---:|---:|---:|
| Referencia inicial | 21 | 0 | 0 | 0 |
| Suite completa con compilación limpia | 38 | 0 | 0 | 0 |
| Solo las pruebas nuevas | 17 | 0 | 0 | 0 |

## Cómo explicarlo en la defensa

Mostrá primero el test unitario del checkout con dos productos. Señalá cómo Mockito entrega el carrito y los productos y cómo se verifican el total, el stock restante y las escrituras al repositorio. Después mostrá el caso de integración que fuerza un error en el segundo ítem. Explicá cómo el mensaje HTTP indica que el stock había bajado dentro de la transacción y cómo las consultas posteriores comprueban que el descuento se revirtió en la base.
