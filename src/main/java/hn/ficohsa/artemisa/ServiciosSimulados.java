package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.PapeleriaCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.ClientesCotizador;
import hn.ficohsa.artemisa.emisor.aplicacion.ClientesEmision;
import hn.ficohsa.artemisa.gestiones.aplicacion.ConsultarGestiones;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("simulado")
class ServiciosSimulados {
    @Bean
    ClientesCotizador clientesCotizadorSimulado(ClientesEmision clientes) {
        return identidad -> {
            var cumplimiento = clientes.verificarCumplimiento(identidad);
            if (cumplimiento != ClientesEmision.Cumplimiento.LIBRE) {
                return Optional.of(new ClientesCotizador.Cliente("", "", "", "", "", "", true, false));
            }
            return Optional.of(clientes.buscar(identidad).map(c -> new ClientesCotizador.Cliente(c.codigo(), c.nombre(),
                "22220000", "", "", "Dirección de prueba", false, false)).orElseGet(() ->
                new ClientesCotizador.Cliente(ClientesCotizador.CODIGO_GENERICO, "", "", "", "", "", false, true)));
        };
    }

    @Bean
    ConsultarGestiones gestionesSimuladas() {
        var registro = LocalDateTime.now().minusDays(1);
        var gestion = new ConsultarGestiones.Gestion(410001, 510001, 1, "Emisión", "Emisión", "Gestión de prueba", 3,
            "Revisión", "Revisión de documentos", "Pendiente", "Abierta", BigDecimal.valueOf(50), registro, registro, null);
        var historial = List.of(new ConsultarGestiones.Movimiento(1, 3, "Revisión", "Revisión de documentos",
            "Pendiente", registro, null));
        return new ConsultarGestiones() {
            @Override
            public List<Gestion> buscar(long numero) {
                return numero == gestion.gestion() || numero == gestion.solicitud() ? List.of(gestion) : List.of();
            }

            @Override
            public Optional<Detalle> detalle(long numero) {
                return numero == gestion.gestion() ? Optional.of(new Detalle(gestion, historial)) : Optional.empty();
            }
        };
    }

    @Bean
    PapeleriaCotizacion.Anexos anexosSimulados() {
        return new PapeleriaCotizacion.Anexos() {
            @Override
            public PapeleriaCotizacion.Anexo obtener(long idepol) {
                return new PapeleriaCotizacion.Anexo(List.of("<h2>Condiciones particulares</h2><p>Cotización simulada " + idepol + "</p>"),
                    "Documento de prueba.");
            }

            @Override
            public void enviar(long idepol, String correo) {
                if (correo.endsWith("@falla.hn")) throw new PapeleriaCotizacion.NoDisponible("El correo simulado fue rechazado.");
            }
        };
    }
}
