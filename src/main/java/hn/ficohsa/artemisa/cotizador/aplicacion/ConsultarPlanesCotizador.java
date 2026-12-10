package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.util.List;

public record ConsultarPlanesCotizador(CatalogosCotizador catalogos) {
    public record Reglas(boolean ubicacion, boolean inventario, boolean equipo,
                         int maximoCertificados, boolean permiteAgregarCertificados) {}
    public record Plan(String clave, String producto, String plan, String revision, String moneda,
                       String descripcion, Reglas reglas) {}

    public List<Plan> ejecutar(String area, String usuario) {
        return catalogos.planes(area, usuario).stream()
            .filter(plan -> usuario.equalsIgnoreCase(plan.usuario()))
            .flatMap(plan -> ClavePlan.leer(plan.clave()).stream()
                .map(clave -> new Plan(clave.texto(), clave.producto(), clave.plan(), clave.revision(),
                    clave.moneda(), plan.descripcion(), reglas(clave.producto()))))
            .toList();
    }

    public static Reglas reglas(String producto) {
        return switch (producto) {
            case "AU01" -> new Reglas(false, false, false, 12, true);
            case "RTEC" -> new Reglas(true, true, true, 12, true);
            case "TDIN" -> new Reglas(true, true, false, 12, true);
            default -> new Reglas(false, false, false, 1, false);
        };
    }
}
