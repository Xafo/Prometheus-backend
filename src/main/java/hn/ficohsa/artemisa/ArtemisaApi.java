package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja;
import hn.ficohsa.artemisa.bandeja.aplicacion.PapeleriaCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.CrearCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.DatosParticulares;
import hn.ficohsa.artemisa.cotizador.aplicacion.RiesgosCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.ClientesCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.BuscarClienteCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.ConsultarPlanesCotizador;
import hn.ficohsa.artemisa.emisor.aplicacion.BuscarClienteEmision;
import hn.ficohsa.artemisa.emisor.aplicacion.ClientesEmision;
import hn.ficohsa.artemisa.emisor.aplicacion.CompletarCliente;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza;
import hn.ficohsa.artemisa.emisor.aplicacion.MejorasEmision;
import hn.ficohsa.artemisa.publico.aplicacion.CotizarPublico;
import hn.ficohsa.artemisa.publico.aplicacion.MantenerCotizadorPublico;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ArtemisaApi {
    @Bean
    BuscarClienteEmision buscarClienteEmision(ClientesEmision clientes) {
        return new BuscarClienteEmision(clientes);
    }

    @Bean
    ConsultarPlanesCotizador consultarPlanesCotizador(CatalogosCotizador catalogos) {
        return new ConsultarPlanesCotizador(catalogos);
    }

    @Bean
    BuscarClienteCotizador buscarClienteCotizador(ClientesCotizador clientes) {
        return new BuscarClienteCotizador(clientes);
    }

    @Bean
    ConsultarBandeja consultarBandeja(ConsultarBandeja.Repositorio repositorio) {
        return new ConsultarBandeja(repositorio);
    }

    @Bean
    CrearCotizacion crearCotizacion(CatalogosCotizador catalogos, ConsultarPlanesCotizador planes,
                                   BuscarClienteCotizador clientes, CrearCotizacion.Escritura escritura) {
        return new CrearCotizacion(catalogos, planes, clientes, escritura);
    }

    @Bean
    CotizarPublico cotizarPublico(CotizarPublico.Configuracion configuracion) {
        return new CotizarPublico(configuracion);
    }

    @Bean
    DatosParticulares datosParticulares(DatosParticulares.Repositorio repositorio) {
        return new DatosParticulares(repositorio);
    }

    @Bean
    MantenerCotizadorPublico mantenerCotizadorPublico(MantenerCotizadorPublico.Almacen almacen) {
        return new MantenerCotizadorPublico(almacen);
    }

    @Bean
    RiesgosCotizacion riesgosCotizacion(RiesgosCotizacion.Repositorio repositorio, CatalogosCotizador catalogos) {
        return new RiesgosCotizacion(repositorio, catalogos);
    }

    @Bean
    EmitirPoliza emitirPoliza(EmitirPoliza.Repositorio repositorio, CatalogosCotizador catalogos) {
        return new EmitirPoliza(repositorio, catalogos);
    }

    @Bean
    MejorasEmision mejorasEmision(MejorasEmision.Repositorio repositorio, EmitirPoliza emision) {
        return new MejorasEmision(repositorio, emision);
    }

    @Bean
    CompletarCliente completarCliente(CompletarCliente.Repositorio repositorio, ClientesEmision busqueda,
                                     CatalogosCotizador catalogos) {
        return new CompletarCliente(repositorio, busqueda, catalogos);
    }

    @Bean
    PapeleriaCotizacion papeleriaCotizacion(PapeleriaCotizacion.Anexos anexos, PapeleriaCotizacion.Renderizador renderizador) {
        return new PapeleriaCotizacion(anexos, renderizador);
    }

    public static void main(String[] argumentos) {
        SpringApplication.run(ArtemisaApi.class, argumentos);
    }
}
