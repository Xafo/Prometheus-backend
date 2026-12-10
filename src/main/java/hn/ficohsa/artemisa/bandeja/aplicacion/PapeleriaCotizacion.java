package hn.ficohsa.artemisa.bandeja.aplicacion;

import java.util.List;

public record PapeleriaCotizacion(Anexos anexos, Renderizador renderizador) {
    public interface Anexos {
        Anexo obtener(long idepol);
        void enviar(long idepol, String correo);
    }

    public interface Renderizador {
        byte[] generar(ConsultarBandeja.Cotizacion cotizacion, Anexo anexo);
    }

    public record Anexo(List<String> bloques, String pie) {}

    public static final class NoDisponible extends RuntimeException {
        public NoDisponible(String mensaje) { super(mensaje); }
    }

    public byte[] pdf(ConsultarBandeja.Cotizacion cotizacion) {
        var anexo = anexos.obtener(cotizacion.idepol());
        if (anexo.bloques().isEmpty()) throw new NoDisponible("La cotización no tiene documentos para imprimir.");
        return renderizador.generar(cotizacion, anexo);
    }

    public void enviar(long idepol, String correo) { anexos.enviar(idepol, correo); }

    public static String correo(String valor) {
        String correo = valor == null ? "" : valor.trim();
        if (correo.length() > 120 || !correo.matches("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+")) {
            throw new IllegalArgumentException("Escribe un correo válido.");
        }
        return correo;
    }
}
