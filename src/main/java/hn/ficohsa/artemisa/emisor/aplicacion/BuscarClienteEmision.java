package hn.ficohsa.artemisa.emisor.aplicacion;

import java.util.Locale;

public record BuscarClienteEmision(ClientesEmision clientes) {
    public enum Estado { DOCUMENTO_INVALIDO, BLOQUEADO, PEP, NO_EXISTE, ENCONTRADO }
    public record Cliente(String codigo, String nombre, String identidad, String tipo, String estado) {}
    public record Resultado(Estado estado, Cliente cliente) {}

    public Resultado ejecutar(String tipo, String valor) {
        var documento = DocumentoEmisor.normalizar(tipo, valor);
        if (documento.isEmpty()) return new Resultado(Estado.DOCUMENTO_INVALIDO, null);

        return switch (clientes.verificarCumplimiento(documento.get())) {
            case BLOQUEADO -> new Resultado(Estado.BLOQUEADO, null);
            case PEP -> new Resultado(Estado.PEP, null);
            case LIBRE -> clientes.buscar(documento.get())
                .map(this::encontrado)
                .orElseGet(() -> new Resultado(Estado.NO_EXISTE, null));
        };
    }

    private Resultado encontrado(ClientesEmision.Cliente cliente) {
        var estado = clientes.estado(cliente.codigo()).filter("ACT"::equals).orElse("VAL");
        var tipo = switch (cliente.tipoPersona() == null ? "" : cliente.tipoPersona().trim().toUpperCase(Locale.ROOT)) {
            case "L", "M" -> "natural";
            case "J", "G", "P", "X" -> "juridico";
            case "E" -> "extranjero";
            default -> "otro";
        };
        return new Resultado(Estado.ENCONTRADO,
            new Cliente(cliente.codigo(), cliente.nombre(), cliente.identidad(), tipo, estado));
    }
}
