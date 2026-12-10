package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.cotizador.aplicacion.RiesgosCotizacion.*;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class RiesgosCotizadorOracle implements Repositorio {
    private static final String C = "WSSO.PKG_COTIZADORES.";
    private final ProcedimientosOracle oracle;

    RiesgosCotizadorOracle(ProcedimientosOracle oracle) { this.oracle = oracle; }

    @Override
    public List<Integer> certificados(long id) {
        return oracle.cursor(C + "CONSULTA_CERT_COTI", (r, n) -> r.getInt("CODIGO"), id);
    }

    @Override
    public void copiarCertificado(long id, int cert) {
        oracle.llamar(C + "SP_COPIA_CERT_RAMO", id, cert);
    }

    @Override
    public List<Cobertura> coberturas(long id, int cert) {
        return oracle.cursor("FICOHSA.PR_INT_EMISOR.CONSULTA_COBERT_DET", (r, n) ->
            new Cobertura(r.getInt("NUMCERT"), t(r, "CODCOBERT"), t(r, "DESCCOBERT"), t(r, "CODMONEDA"),
                valor(r, "MTOSUMASEG"), valor(r, "TASA"), valor(r, "MTOPRIMA"), t(r, "PORCDEDUC"), t(r, "PORCCOA"),
                valor(r, "MTODEDUC"), valor(r, "MTODEDMIN"), valor(r, "MTODEDMAX")), id, cert);
    }

    @Override
    public List<Ubicacion> ubicaciones(long id, int cert) {
        return oracle.cursor(C + "SP_DIRECCION_RIESDO", (r, n) -> new Ubicacion(r.getLong("IDEDIREC"),
            sinPunto(r, "PAIS"), sinPunto(r, "DEPARTAMENTO"), sinPunto(r, "MUNICIPIO"), sinPunto(r, "ZONA"),
            t(r, "ZONASISMICA"), sinPunto(r, "LOCALIDAD"), t(r, "AVENIDA"), t(r, "EDIFICIO"), t(r, "NUMERO"),
            t(r, "APARTAMENTO"), t(r, "SECTOR"), t(r, "MANZANA"), t(r, "LOTE"), t(r, "COMPLEMENTO"),
            valor(r, "PORCSUMAASEG")), id, cert);
    }

    @Override
    public void guardarUbicacion(long id, int cert, NuevaUbicacion u, Grados latitud, Grados longitud) {
        oracle.llamar(C + "SP_CREA_DIRECION_RIESGO", id, cert, u.pais(), punto(u.departamento()), punto(u.ciudad()),
            punto(u.municipio()), punto(u.zonaSismica()), punto(u.colonia()), u.calle(), u.edificio(), u.numero(),
            u.apartamento(), u.sector(), u.manzana(), u.lote(), u.complemento(), "100",
            latitud.hemisferio(), Integer.toString(latitud.grados()), Integer.toString(latitud.minutos()), latitud.segundos().toPlainString(),
            longitud.hemisferio(), Integer.toString(longitud.grados()), Integer.toString(longitud.minutos()), longitud.segundos().toPlainString());
    }

    @Override
    public void borrarUbicaciones(long id, int cert) { oracle.llamar(C + "SP_BORRAR_DIRECCION_RIESGO", id, cert); }

    @Override
    public List<Item> inventario(long id, int cert) {
        return oracle.cursor(C + "SP_INVENTARIO_RIESGO", (r, n) -> new Item(r.getLong("INVENTARIOCERTID"),
            t(r, "TIPO"), t(r, "NOMBRE"), t(r, "DESCRIPCION"), valor(r, "VALOR")), id, cert);
    }

    @Override
    public void guardarItem(long id, int cert, NuevoItem item, String descripcion) {
        oracle.llamar(C + "SP_CREA_INVENTARIO_RIESGO", id, cert, item.grupo(), descripcion, item.nombre(), item.valor());
    }

    @Override
    public void borrarItem(long id, int cert, Item item) {
        oracle.llamar(C + "SP_BORRAR_INVENTARIO_RIESGO", id, cert, item.tipo(), item.id());
    }

    @Override
    public List<Equipo> equipos(long id, int cert) {
        return oracle.cursor(C + "SP_EQUIPO_RIESGO", (r, n) -> new Equipo(r.getLong("INVENTARIOCERTID"),
            t(r, "MARCA"), t(r, "MODELO"), t(r, "ASIGNADO"), t(r, "NUMERO_SERIE"), t(r, "CHASIS"), t(r, "NOMBRE")), id, cert);
    }

    @Override
    public void guardarEquipo(long id, int cert, NuevoEquipo equipo) {
        oracle.llamar(C + "SP_CREA_EQUIPO_RIESGO", id, cert, equipo.marca(), equipo.modelo(), equipo.anio(),
            equipo.serie(), equipo.sumaAsegurada().toPlainString(), equipo.tipo());
    }

    @Override
    public void borrarEquipo(long id, int cert, long equipo) {
        oracle.llamar(C + "SP_BORRAR_EQUIPO_RIESGO", id, cert, equipo);
    }

    private static String punto(String v) { return v == null || v.isBlank() ? "." : v.trim(); }
    private static String t(ResultSet r, String campo) throws SQLException { return Objects.toString(r.getString(campo), "").trim(); }
    private static String sinPunto(ResultSet r, String c) throws SQLException { var v = t(r, c); return ".".equals(v) ? "" : v; }
    private static BigDecimal valor(ResultSet r, String c) throws SQLException { return Objects.requireNonNullElse(r.getBigDecimal(c), BigDecimal.ZERO); }
}
