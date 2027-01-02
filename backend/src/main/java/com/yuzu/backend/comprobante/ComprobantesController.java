package com.yuzu.backend.comprobante;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.caja.TicketService;
import com.yuzu.backend.caja.TicketVentaDto;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.informes.PeriodoInforme;

/** La pantalla "Boletas y facturas" (administrador y cajero, ver SecurityConfig). */
@RestController
@RequestMapping("/api/comprobantes")
public class ComprobantesController {

    private final ComprobantesService servicio;
    private final TicketService tickets;

    public ComprobantesController(ComprobantesService servicio, TicketService tickets) {
        this.servicio = servicio;
        this.tickets = tickets;
    }

    /** Del día "desde" al día "hasta" (AAAA-MM-DD, hora de Lima). */
    @GetMapping
    public List<ComprobanteFilaDto> listar(@RequestParam String desde, @RequestParam String hasta) {
        return servicio.listar(PeriodoInforme.de(desde, hasta));
    }

    /** El documento de una venta, para verlo o imprimirlo (también si fue anulada). */
    @GetMapping("/ventas/{pedidoId}")
    public TicketVentaDto documento(@PathVariable Long pedidoId) {
        return tickets.documento(pedidoId);
    }

    @GetMapping("/notas/{notaId}")
    public TicketVentaDto nota(@PathVariable Long notaId) {
        ComprobantesService.Nota nota = servicio.nota(notaId);
        return tickets.documento(nota.pedidoId()).conNota(nota.comprobante());
    }

    /** El RUC del negocio (null si falta): sin él no se puede elegir boleta ni factura. */
    @GetMapping("/emisor")
    public Map<String, String> emisor() {
        String ruc = servicio.rucDelNegocio(SesionActual.restauranteId());
        return Map.of("ruc", ruc == null ? "" : ruc);
    }

    /** Nombre y dirección usados antes con ese DNI o RUC; sin nada si es la primera vez. */
    @GetMapping("/cliente")
    public ResponseEntity<ComprobanteRequest> cliente(@RequestParam String documento) {
        return servicio.clientePorDocumento(documento.trim())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
