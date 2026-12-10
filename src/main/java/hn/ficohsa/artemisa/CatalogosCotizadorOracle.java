package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.ClavePlan;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class CatalogosCotizadorOracle implements CatalogosCotizador {
    private static final String COTIZADOR = "WSSO.PKG_COTIZADORES.";
    private static final String CATALOGO = "FICOHSA.PR_INT_CATALOGO.";
    private final ProcedimientosOracle oracle;

    CatalogosCotizadorOracle(ProcedimientosOracle oracle) {
        this.oracle = oracle;
    }

    @Override
    public List<Opcion> areas() {
        return oracle.cursor(COTIZADOR + "SP_OBTENER_AREA_COT",
            (r, n) -> new Opcion(r.getString("CODIGO"), r.getString("DESCRIPCION")), (Object) null);
    }

    @Override
    public List<PlanAsignado> planes(String area, String usuario) {
        return oracle.cursor("FICOHSA.consultaadmin_lval",
            (r, n) -> new PlanAsignado(r.getString(2), java.util.Objects.toString(r.getString(1), ""), r.getString(4)),
            area, usuario);
    }

    @Override
    public List<Opcion> monedas(String producto) {
        boolean autos = "AU01".equalsIgnoreCase(producto);
        return oracle.cursor(autos ? COTIZADOR + "CONSULTA_MONEDA_COTI_AUTO" : CATALOGO + "LISTA_MONEDA",
            (r, n) -> new Opcion(r.getString("CCODMONEDA"), r.getString("CDESCMONEDA")),
            autos ? new Object[0] : new Object[]{null});
    }

    @Override
    public List<Opcion> sucursales() {
        return oracle.cursor(CATALOGO + "GET_OFICINAS",
            (r, n) -> new Opcion(r.getString("CODLVAL"), r.getString("DESCRIP")));
    }

    @Override
    public List<Opcion> puntosServicio(String intermediario) {
        return oracle.cursor(COTIZADOR + "sp_retorna_puntoservicio",
            (r, n) -> new Opcion(r.getString("CODIGO"), r.getString("DESCRIPCION")), intermediario);
    }

    @Override
    public Boolean vigente(ClavePlan plan) {
        var filas = oracle.cursor(COTIZADOR + "CONSULTA_FECHA_VENCIMIENTO_PLAN", (r, n) -> r.getInt(1),
            plan.producto(), plan.plan(), plan.revision());
        return filas.isEmpty() ? null : filas.get(0) > 0;
    }

    @Override
    public List<Opcion> departamentos(String pais) {
        return oracle.cursor("WSSO.PKG_BPM.sp_obtiene_pais_estado",
            (r, n) -> new Opcion(r.getString("codestado"), r.getString("descestado")), pais);
    }

    @Override
    public List<Opcion> ciudades(String pais, String departamento) {
        return oracle.cursor("WSSO.PKG_BPM.sp_obtiene_pais_ciudad",
            (r, n) -> new Opcion(r.getString("codciudad"), r.getString("descciudad")), pais, departamento);
    }

    @Override
    public List<Opcion> municipios(String pais, String departamento, String ciudad) {
        return oracle.cursor("WSSO.PKG_BPM.sp_obtiene_pais_municipio",
            (r, n) -> new Opcion(r.getString("codmunicipio"), r.getString("descmunicipio")), pais, departamento, ciudad);
    }

    @Override
    public List<Opcion> zonas(String pais, String departamento, String ciudad, String municipio) {
        return oracle.cursor("WSSO.PKG_BPM.sp_obtiene_pais_zona",
            (r, n) -> new Opcion(r.getString("CODCOLONIA"), r.getString("DESCRIPCION")), pais, departamento, ciudad, municipio);
    }

    @Override
    public List<Opcion> zonasSismicas(String pais, String departamento, String ciudad) {
        return oracle.cursor("WSSO.PKG_COTIZADORES.SP_OBTENER_ZONA_SISMICA",
            (r, n) -> new Opcion(r.getString("CODIGO"), r.getString("DESCRIPCION")), pais, departamento, ciudad);
    }

    @Override
    public List<Opcion> tiposInventario(ClavePlan plan) {
        return oracle.cursor("WSSO.PKG_COTIZADORES.SP_OBTENER_TIPO_INVENTARIO",
            (r, n) -> new Opcion(r.getString("CODIGO"), r.getString("DESCRIPCION")), plan.producto(), plan.plan(), plan.revision());
    }

    @Override
    public List<Opcion> tiposEquipo() {
        return oracle.cursor("WSSO.PKG_COTIZADORES.sp_obtiene_tipo",
            (r, n) -> new Opcion(r.getString("CODLVAL"), r.getString("DESCRIP")));
    }
}
