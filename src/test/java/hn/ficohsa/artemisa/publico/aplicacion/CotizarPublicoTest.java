package hn.ficohsa.artemisa.publico.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CotizarPublicoTest {
    @Test
    void calculaTasaImpuestoYGastosDeLaTarifaPublicada() {
        var campo = new CotizarPublico.Campo("MONTO", "Monto", "Numero", null, BigDecimal.ONE, null, true);
        var catalogo = new CotizarPublico.Catalogo(List.of(campo), List.of(), List.of());
        var base = new CotizarPublico.Paso(1, "Rangos", "Prima", "MONTO", null,
            null, null, null, null, null,
            List.of(new CotizarPublico.Fila(null, BigDecimal.ONE, null, new BigDecimal("0.02"))));
        var impuesto = new CotizarPublico.Paso(2, "Recargo", "Impuesto", null, null, null, null,
            "Porcentaje", new BigDecimal("15"), "PrimaNeta", null);
        var gastos = new CotizarPublico.Paso(3, "Recargo", "Gastos", null, null, null, null,
            "Sumar", new BigDecimal("50"), null, null);
        var version = new CotizarPublico.Tarifa(1, "Publicada", null, null, List.of(base, impuesto, gastos));
        var borrador = new CotizarPublico.Tarifa(2, "Borrador", null, null, List.of());
        var plan = new CotizarPublico.Plan("PRUEBA", "Tarifa de prueba", null, true, null, "L",
            List.of(new CotizarPublico.PlanCampo("MONTO", true, true, true, 1)), List.of(version, borrador));
        var servicio = new CotizarPublico(() -> new CotizarPublico.Datos(catalogo, List.of(plan)));
        assertEquals("PRUEBA", servicio.planes().get(0).codigo());
        assertEquals("NUMERO", servicio.formulario("prueba").campos().get(0).tipoDato());
        var oferta = servicio.cotizar(new CotizarPublico.Solicitud("PRUEBA", Map.of("monto", "10,000"))).oferta();
        assertEquals(1, oferta.version());
        assertEquals(new BigDecimal("200.00"), oferta.primaNeta());
        assertEquals(new BigDecimal("30.00"), oferta.impuesto());
        assertEquals(new BigDecimal("280.00"), oferta.total());
    }
}
