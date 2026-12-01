package ar.edu.uade.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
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

import ar.edu.uade.catalogo.dto.CarritoResponse;
import ar.edu.uade.catalogo.dto.ItemCarritoRequest;
import ar.edu.uade.catalogo.exception.RecursoNoEncontradoException;
import ar.edu.uade.catalogo.model.Carrito;
import ar.edu.uade.catalogo.model.ItemCarrito;
import ar.edu.uade.catalogo.model.Producto;
import ar.edu.uade.catalogo.model.Usuario;
import ar.edu.uade.catalogo.repository.CarritoRepository;
import ar.edu.uade.catalogo.repository.ItemCarritoRepository;
import ar.edu.uade.catalogo.repository.ProductoRepository;
import ar.edu.uade.catalogo.repository.UsuarioRepository;
import ar.edu.uade.catalogo.service.CarritoService;

@ExtendWith(MockitoExtension.class)
class CarritoServiceOperacionesTest {
    private static final long USUARIO_ID = 1L;
    private static final long CARRITO_ID = 20L;
    private static final long PRODUCTO_ID = 10L;
    private static final long ITEM_ID = 30L;

    @Mock private CarritoRepository carritos;
    @Mock private ProductoRepository productos;
    @Mock private UsuarioRepository usuarios;
    @Mock private ItemCarritoRepository items;
    @InjectMocks private CarritoService servicio;

    private Carrito carrito;
    private Producto producto;
    private ItemCarrito item;

    @BeforeEach
    void prepararCarrito() {
        carrito = new Carrito();
        carrito.setId(CARRITO_ID);
        carrito.setUsuario(Usuario.builder().id(USUARIO_ID).build());

        producto = new Producto();
        producto.setId(PRODUCTO_ID);
        producto.setNombre("Alimento");
        producto.setPrecio(new BigDecimal("19.90"));
        producto.setStock(5);

        item = new ItemCarrito();
        item.setId(ITEM_ID);
        item.setCarrito(carrito);
        item.setProducto(producto);
        item.setCantidad(2);
        carrito.getItems().add(item);
        when(carritos.findByUsuarioId(USUARIO_ID)).thenReturn(Optional.of(carrito));
    }

    @Test
    void sumarProductoReutilizaElItemExistenteYRecalculaElTotal() {
        when(productos.findById(PRODUCTO_ID)).thenReturn(Optional.of(producto));
        when(items.findFirstByCarrito_IdAndProducto_Id(CARRITO_ID, PRODUCTO_ID)).thenReturn(Optional.of(item));
        when(carritos.save(carrito)).thenAnswer(returnsFirstArg());

        CarritoResponse resultado = servicio.agregarProducto(USUARIO_ID, new ItemCarritoRequest(PRODUCTO_ID, 1));

        assertThat(carrito.getItems()).containsExactly(item);
        assertThat(resultado.items()).singleElement().satisfies(linea -> {
            assertThat(linea.cantidad()).isEqualTo(3);
            assertThat(linea.subtotal()).isEqualByComparingTo("59.70");
        });
        assertThat(resultado.total()).isEqualByComparingTo("59.70");
        assertThat(producto.getStock()).isEqualTo(5);
        verify(carritos).save(carrito);
    }

    @Test
    void actualizarCantidadReemplazaLaAnteriorYAdmiteTodoElStock() {
        when(items.findByIdAndCarrito_Id(ITEM_ID, CARRITO_ID)).thenReturn(Optional.of(item));
        when(carritos.save(carrito)).thenAnswer(returnsFirstArg());

        CarritoResponse resultado = servicio.actualizarCantidad(USUARIO_ID, ITEM_ID, 5);

        assertThat(item.getCantidad()).isEqualTo(5);
        assertThat(resultado.total()).isEqualByComparingTo("99.50");
        assertThat(producto.getStock()).isEqualTo(5);
        verify(carritos).save(carrito);
    }

    @Test
    void eliminarItemInexistenteEnElCarritoNoModificaElContenido() {
        long idInexistente = 31L;
        when(items.findByIdAndCarrito_Id(idInexistente, CARRITO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.eliminarProducto(USUARIO_ID, idInexistente))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("item con id: 31");
        assertThat(carrito.getItems()).containsExactly(item);
        verify(carritos, never()).save(any());
    }

    @Test
    void eliminaSoloElItemPedido() {
        ItemCarrito otroItem = new ItemCarrito();
        otroItem.setId(31L);
        otroItem.setCarrito(carrito);
        otroItem.setProducto(producto);
        otroItem.setCantidad(1);
        carrito.getItems().add(otroItem);
        when(items.findByIdAndCarrito_Id(ITEM_ID, CARRITO_ID)).thenReturn(Optional.of(item));
        when(carritos.save(carrito)).thenAnswer(returnsFirstArg());

        CarritoResponse resultado = servicio.eliminarProducto(USUARIO_ID, ITEM_ID);

        assertThat(carrito.getItems()).containsExactly(otroItem);
        assertThat(resultado.total()).isEqualByComparingTo("19.90");
        verify(carritos).save(carrito);
    }

    @Test
    void vaciaElCarritoYDevuelveTotalCero() {
        when(carritos.save(carrito)).thenAnswer(returnsFirstArg());

        CarritoResponse resultado = servicio.vaciarCarrito(USUARIO_ID);

        assertThat(carrito.getItems()).isEmpty();
        assertThat(resultado.items()).isEmpty();
        assertThat(resultado.total()).isEqualByComparingTo("0");
        verify(carritos).save(carrito);
        verifyNoInteractions(items, productos, usuarios);
    }
}
