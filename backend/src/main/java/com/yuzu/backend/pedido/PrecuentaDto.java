package com.yuzu.backend.pedido;

import com.yuzu.backend.impresion.DocumentoImpresionDto;

/** La respuesta al sacar la precuenta: la cuenta como quedó y el documento para imprimir. */
public record PrecuentaDto(PedidoDto pedido, DocumentoImpresionDto documento) {
}
