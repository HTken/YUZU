package com.yuzu.backend.catalogo;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Los 7 precios (de lunes a domingo) en una sola columna, separados por comas. */
@Converter
public class PreciosDiaConverter implements AttributeConverter<List<BigDecimal>, String> {

    @Override
    public String convertToDatabaseColumn(List<BigDecimal> precios) {
        return precios == null || precios.isEmpty() ? null
                : precios.stream().map(BigDecimal::toPlainString).collect(Collectors.joining(","));
    }

    @Override
    public List<BigDecimal> convertToEntityAttribute(String texto) {
        return texto == null || texto.isBlank() ? null
                : Arrays.stream(texto.split(",")).map(BigDecimal::new).toList();
    }
}
