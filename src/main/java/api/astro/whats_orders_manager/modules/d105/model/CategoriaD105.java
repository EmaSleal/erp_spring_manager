package api.astro.whats_orders_manager.modules.d105.model;

import java.util.List;

/** Categorías del D-105 (T-070, ADR-075): cada una con su factor por vigencia. El orden del enum es el de los reportes. */
public enum CategoriaD105 {
    CAT_13("13 %"),
    CAT_2("2 %"),
    CAT_1("1 %"),
    CAT_4("4 %"),
    EXENTAS("Exentas"),
    PROVEEDOR_RTS("Proveedor del régimen simplificado");

    private final String etiqueta;

    CategoriaD105(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public static List<CategoriaD105> ordenadas() {
        return List.of(values());
    }
}
