package ar.edu.uade.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.uade.catalogo.model.Carrito;
import ar.edu.uade.catalogo.model.Categoria;
import ar.edu.uade.catalogo.model.Compra;
import ar.edu.uade.catalogo.model.ItemCarrito;
import ar.edu.uade.catalogo.model.Producto;
import ar.edu.uade.catalogo.model.Usuario;
import ar.edu.uade.catalogo.repository.CarritoRepository;
import ar.edu.uade.catalogo.repository.CategoriaRepository;
import ar.edu.uade.catalogo.repository.CompraRepository;
import ar.edu.uade.catalogo.repository.ItemCarritoRepository;
import ar.edu.uade.catalogo.repository.ProductoRepository;
import ar.edu.uade.catalogo.repository.UsuarioRepository;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:compras_api_test;MODE=MySQL;DATABASE_TO_UPPER=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompraApiIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CategoriaRepository categorias;
    @Autowired private ProductoRepository productos;
    @Autowired private CarritoRepository carritos;
    @Autowired private ItemCarritoRepository items;
    @Autowired private CompraRepository compras;

    @Test
    void revierteElDescuentoDeStockSiUnSegundoItemHaceFallarElCheckout() throws Exception {
        // Arrange
        Usuario comprador = crearUsuario("rollback");
        Producto producto = crearProducto(comprador);
        Carrito carrito = new Carrito();
        carrito.setUsuario(comprador);
        carritos.save(carrito);

        // Cada item puede comprarse por separado. Juntos superan el stock.
        ItemCarrito primero = guardarItem(carrito, producto, 2);
        ItemCarrito segundo = guardarItem(carrito, producto, 2);

        // Act y Assert HTTP
        mvc.perform(post("/api/compras/checkout/{usuarioId}", comprador.getId())
                        .with(user(comprador.getCorreo()).roles("CLIENTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Stock insuficiente")))
                .andExpect(jsonPath("$.message", containsString("Disponible: 1")));

        // Las consultas se ejecutan una vez finalizada la transaccion del checkout.
        assertThat(productos.findById(producto.getId()).orElseThrow().getStock()).isEqualTo(3);
        assertThat(items.findById(primero.getId()).orElseThrow().getCantidad()).isEqualTo(2);
        assertThat(items.findById(segundo.getId()).orElseThrow().getCantidad()).isEqualTo(2);
        assertThat(compras.findByCompradorIdOrderByRealizadaEnDesc(comprador.getId())).isEmpty();
    }

    @Test
    @Transactional
    void listaLasComprasDeDistintosUsuariosDeLaMasRecienteALaMasAntigua() throws Exception {
        Usuario primero = crearUsuario("historial1");
        Usuario segundo = crearUsuario("historial2");
        LocalDateTime fecha = LocalDateTime.of(2025, 5, 10, 12, 0);
        Compra anterior = guardarCompra(primero, fecha);
        Compra reciente = guardarCompra(segundo, fecha.plusDays(1));

        mvc.perform(get("/api/compras").with(user("admin@pruebas.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(reciente.getId()))
                .andExpect(jsonPath("$[0].usuarioId").value(segundo.getId()))
                .andExpect(jsonPath("$[1].id").value(anterior.getId()))
                .andExpect(jsonPath("$[1].usuarioId").value(primero.getId()));
    }

    @Test
    void requiereAutenticacionAntesDeIniciarCheckout() throws Exception {
        mvc.perform(post("/api/compras/checkout/{usuarioId}", 1L))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void actualizarCantidadConJsonIncompletoDevuelveErrorDeFormato() throws Exception {
        mvc.perform(put("/api/carrito/{usuarioId}/items/{itemId}", 1L, 2L)
                        .with(user("cliente@pruebas.test").roles("CLIENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/carrito/1/items/2"))
                .andExpect(jsonPath("$.message", containsString("formato")));
    }

    private Usuario crearUsuario(String nombreUsuario) {
        return usuarios.save(Usuario.builder()
                .nombreUsuario(nombreUsuario)
                .correo(nombreUsuario + "@pruebas.test")
                .clave("solo-pruebas")
                .nombre("Usuario")
                .apellido("De prueba")
                .build());
    }

    private Producto crearProducto(Usuario creador) {
        Categoria categoria = new Categoria();
        categoria.setNombre("Alimentos");

        Producto producto = new Producto();
        producto.setNombre("Alimento");
        producto.setPrecio(new BigDecimal("12.35"));
        producto.setStock(3);
        producto.setCategoria(categorias.save(categoria));
        producto.setCreador(creador);
        return productos.save(producto);
    }

    private ItemCarrito guardarItem(Carrito carrito, Producto producto, int cantidad) {
        ItemCarrito item = new ItemCarrito();
        item.setCarrito(carrito);
        item.setProducto(producto);
        item.setCantidad(cantidad);
        return items.save(item);
    }

    private Compra guardarCompra(Usuario comprador, LocalDateTime fecha) {
        Compra compra = new Compra();
        compra.setComprador(comprador);
        compra.setRealizadaEn(fecha);
        return compras.save(compra);
    }
}
