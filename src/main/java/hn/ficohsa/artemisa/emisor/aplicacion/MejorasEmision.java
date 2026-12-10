package hn.ficohsa.artemisa.emisor.aplicacion;

import static hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.*;

import java.util.List;

public record MejorasEmision(Repositorio repositorio, EmitirPoliza emision) {
    public record Pendiente(long gestion, String fecha, String cliente, int etapa) {}
    public record Referencia(long idepol, String numero, String cliente, String producto, String plan, String revision, String moneda) {}

    public interface Repositorio {
        List<Pendiente> listar(String usuario);
        Referencia poliza(long gestion, Contexto contexto);
        Long vinculada(long idepol, String usuario);
        Long crear(long idepol, String usuario, String observacion);
        boolean cerrar(long gestion, String usuario);
    }

    public long solicitar(Expediente e, Contexto c, String observacion) {
        if (e.colectiva()) throw soloNormal();
        String texto = observacion == null ? "" : observacion.trim();
        if (texto.isEmpty() || texto.length() > 1000) throw invalido("observacion", "Escribe una observación de 1 a 1000 caracteres.");
        if (emision.repositorio().planes(c).stream().noneMatch(p -> p.idEmiWeb() == e.plan().idEmiWeb())) throw noValida();
        if (!emision.repositorio().prima(e).calculada())
            throw new Rechazo(409, "PRIMA_SIN_CALCULAR", null, "Calcula la prima antes de pedir una mejora.");
        var abierta = repositorio.vinculada(e.poliza().idepol(), c.usuario());
        if (abierta != null) return abierta;
        var nueva = repositorio.crear(e.poliza().idepol(), c.usuario(), texto);
        if (nueva == null) throw new Rechazo(422, "MEJORA_NO_CREADA", null, "No se pudo solicitar la mejora.");
        return nueva;
    }

    public Expediente retomar(long gestion, Contexto c) {
        var p = repositorio.poliza(gestion, c);
        if (p == null) throw noValida();
        var plan = emision.repositorio().planes(c).stream().filter(k -> k.producto().equals(p.producto())
            && k.plan().equals(p.plan()) && k.revision().equals(p.revision())).findFirst().orElseThrow(MejorasEmision::noValida);
        return new Expediente(new Poliza(p.idepol(), p.numero(), 1), p.cliente(), plan, p.moneda(), false, gestion);
    }

    public void verificarAntesDeEmitir(Expediente e, Contexto c) {
        if (e.colectiva()) return;
        if (e.gestion() == null) {
            if (repositorio.vinculada(e.poliza().idepol(), c.usuario()) != null) {
                throw new Rechazo(409, "GESTION_PENDIENTE", null, "Retoma la póliza desde Mejoras pendientes para emitirla.");
            }
            return;
        }
        var p = repositorio.poliza(e.gestion(), c);
        if (p == null || p.idepol() != e.poliza().idepol())
            throw new Rechazo(409, "GESTION_NO_CORRESPONDE", null, "La gestión ya no corresponde a la póliza en emisión.");
    }

    public static Rechazo soloNormal() {
        return new Rechazo(409, "MEJORA_COLECTIVA", null, "Las mejoras se solicitan para pólizas individuales.");
    }

    private static Rechazo noValida() {
        return new Rechazo(404, "MEJORA_NO_VALIDA", null, "No encontramos una mejora para el intermediario activo.");
    }
}
