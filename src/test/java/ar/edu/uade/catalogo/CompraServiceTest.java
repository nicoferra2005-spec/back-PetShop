package ar.edu.uade.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ar.edu.uade.catalogo.dto.CompraResponse;
import ar.edu.uade.catalogo.exception.CarritoVacioException;
import ar.edu.uade.catalogo.exception.DatosInvalidosException;
import ar.edu.uade.catalogo.exception.ProductoNoDisponibleException;
import ar.edu.uade.catalogo.exception.RecursoNoEncontradoException;
import ar.edu.uade.catalogo.model.Carrito;
import ar.edu.uade.catalogo.model.ItemCarrito;
import ar.edu.uade.catalogo.model.Producto;
import ar.edu.uade.catalogo.model.Usuario;
import ar.edu.uade.catalogo.repository.CarritoRepository;
import ar.edu.uade.catalogo.repository.CompraRepository;
import ar.edu.uade.catalogo.repository.ProductoRepository;
import ar.edu.uade.catalogo.service.CompraService;

@ExtendWith(MockitoExtension.class)
class CompraServiceTest {
    private static final long USUARIO_ID = 1L;

    @Mock private CarritoRepository carritos;
    @Mock private CompraRepository compras;
    @Mock private ProductoRepository productos;
    @InjectMocks private CompraService servicio;

    private Carrito carrito;

    @BeforeEach
    void prepararCarrito() {
        carrito = new Carrito();
        carrito.setUsuario(Usuario.builder().id(USUARIO_ID).build());
    }

    @Test
    void calculaTotalDeDosProductosYDescuentaHastaElUltimoDisponible() {
        // Arrange
        Producto alimento = producto(10L, "Alimento", "12.35", 2);
        Producto juguete = producto(11L, "Juguete", "3.25", 5);
        agregarItem(alimento, 2);
        agregarItem(juguete, 3);
        when(carritos.findByUsuarioId(USUARIO_ID)).thenReturn(Optional.of(carrito));
        when(productos.findById(10L)).thenReturn(Optional.of(alimento));
        when(productos.findById(11L)).thenReturn(Optional.of(juguete));
        when(compras.save(any())).thenAnswer(returnsFirstArg());

        // Act
        CompraResponse resultado = servicio.checkout(USUARIO_ID);

        // Assert
        assertThat(resultado.usuarioId()).isEqualTo(USUARIO_ID);
        assertThat(resultado.total()).isEqualByComparingTo("34.45");
        assertThat(resultado.lineas()).satisfiesExactly(
                linea -> {
                    assertThat(linea.productoId()).isEqualTo(10L);
                    assertThat(linea.cantidad()).isEqualTo(2);
                    assertThat(linea.precioUnitario()).isEqualByComparingTo("12.35");
                    assertThat(linea.subtotal()).isEqualByComparingTo("24.70");
                },
                linea -> {
                    assertThat(linea.productoId()).isEqualTo(11L);
                    assertThat(linea.cantidad()).isEqualTo(3);
                    assertThat(linea.subtotal()).isEqualByComparingTo("9.75");
                });
        assertThat(alimento.getStock()).isZero();
        assertThat(juguete.getStock()).isEqualTo(2);
        assertThat(carrito.getItems()).isEmpty();
        verify(productos).save(alimento);
        verify(productos).save(juguete);
        verify(compras).save(any());
        verify(carritos).save(carrito);
    }

    @Test
    void rechazaCheckoutSinUsuarioAntesDeConsultarRepositorios() {
        assertThatThrownBy(() -> servicio.checkout(null))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("id del usuario");
        verifyNoInteractions(carritos, compras, productos);
    }

    @Test
    void rechazaCheckoutCuandoElUsuarioNoTieneCarrito() {
        when(carritos.findByUsuarioId(USUARIO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.checkout(USUARIO_ID))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("no tiene un carrito");
        verifyNoInteractions(compras, productos);
        verify(carritos, never()).save(any());
    }

    @Test
    void rechazaCheckoutConCarritoVacioSinConsultarProductos() {
        when(carritos.findByUsuarioId(USUARIO_ID)).thenReturn(Optional.of(carrito));

        assertThatThrownBy(() -> servicio.checkout(USUARIO_ID))
                .isInstanceOf(CarritoVacioException.class);
        verifyNoInteractions(compras, productos);
        verify(carritos, never()).save(any());
    }

    @Test
    void rechazaCheckoutSiLaCantidadGuardadaEsCero() {
        Producto alimento = producto(10L, "Alimento", "12.35", 2);
        agregarItem(alimento, 0);
        when(carritos.findByUsuarioId(USUARIO_ID)).thenReturn(Optional.of(carrito));
        when(productos.findById(10L)).thenReturn(Optional.of(alimento));

        assertThatThrownBy(() -> servicio.checkout(USUARIO_ID))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("cantidad");
        assertThat(alimento.getStock()).isEqualTo(2);
        assertThat(carrito.getItems()).hasSize(1);
        verify(productos, never()).save(any());
        verifyNoInteractions(compras);
    }

    @Test
    void rechazaCheckoutSiElProductoYaNoEstaDisponible() {
        Producto alimento = producto(10L, "Alimento", "12.35", 2);
        alimento.setDisponible(false);
        agregarItem(alimento, 1);
        when(carritos.findByUsuarioId(USUARIO_ID)).thenReturn(Optional.of(carrito));
        when(productos.findById(10L)).thenReturn(Optional.of(alimento));

        assertThatThrownBy(() -> servicio.checkout(USUARIO_ID))
                .isInstanceOf(ProductoNoDisponibleException.class)
                .hasMessageContaining("Alimento");
        assertThat(alimento.getStock()).isEqualTo(2);
        verify(productos, never()).save(any());
        verifyNoInteractions(compras);
    }

    @Test
    void rechazaCheckoutSiNoSeEncuentraUnProductoDelCarrito() {
        agregarItem(producto(10L, "Alimento", "12.35", 2), 1);
        when(carritos.findByUsuarioId(USUARIO_ID)).thenReturn(Optional.of(carrito));
        when(productos.findById(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.checkout(USUARIO_ID))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("producto con id: 10");
        assertThat(carrito.getItems()).hasSize(1);
        verify(productos, never()).save(any());
        verifyNoInteractions(compras);
    }

    @Test
    void informaCuandoLaCompraConsultadaNoExiste() {
        when(compras.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.buscarPorId(99L))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("compra con id: 99");
        verify(compras).findById(99L);
    }

    private Producto producto(long id, String nombre, String precio, int stock) {
        Producto producto = new Producto();
        producto.setId(id);
        producto.setNombre(nombre);
        producto.setPrecio(new BigDecimal(precio));
        producto.setStock(stock);
        return producto;
    }

    private void agregarItem(Producto producto, int cantidad) {
        ItemCarrito item = new ItemCarrito();
        item.setCarrito(carrito);
        item.setProducto(producto);
        item.setCantidad(cantidad);
        carrito.getItems().add(item);
    }
}
