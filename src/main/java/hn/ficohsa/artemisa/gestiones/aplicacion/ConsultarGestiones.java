package hn.ficohsa.artemisa.gestiones.aplicacion;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ConsultarGestiones {
    record Gestion(long gestion, long solicitud, int codProceso, String proceso, String tipoGestion,
                   String descripcion, int codEtapa, String etapa, String etapaDescripcion,
                   String estadoEtapa, String estado, BigDecimal avance, LocalDateTime fechaRegistro,
                   LocalDateTime fechaAsignacion, LocalDateTime fechaFin) {}
    record Movimiento(long correlativo, int codEtapa, String etapa, String etapaDescripcion,
                      String estadoEtapa, LocalDateTime fechaAsignacion, LocalDateTime fechaFin) {}
    record Detalle(Gestion gestion, List<Movimiento> historial) {}

    List<Gestion> buscar(long numero);
    Optional<Detalle> detalle(long gestion);
}
