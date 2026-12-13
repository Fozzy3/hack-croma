package com.hackcroma.ciudadania.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RutasTest {

    @Test
    void laTutelaSoloSeAconsejaConUrgenciaOPeticionVencida() {
        assertThat(Ruta.aconsejar(false, false, false).ruta()).isEqualTo("peticion");
        assertThat(Ruta.aconsejar(false, false, true).ruta()).isEqualTo("veeduria");
        assertThat(Ruta.aconsejar(true, false, true).ruta()).isEqualTo("tutela");
        assertThat(Ruta.aconsejar(false, true, false).ruta()).isEqualTo("tutela");
    }

    @Test
    void cadaRutaCitaSuNorma() {
        assertThat(Ruta.values()).allSatisfy(r -> assertThat(r.fuentes).isNotEmpty()
                .allSatisfy(f -> assertThat(f.url()).startsWith("https://")));
    }

    @Test
    void elPlazoSaltaFinesDeSemanaYFestivos() {
        assertThat(DiasHabiles.pascua(2026)).isEqualTo(LocalDate.of(2026, 4, 5));
        assertThat(DiasHabiles.festivo(LocalDate.of(2026, 4, 3))).isTrue();     // Viernes Santo
        assertThat(DiasHabiles.festivo(LocalDate.of(2026, 6, 8))).isTrue();     // Corpus Christi
        assertThat(DiasHabiles.festivo(LocalDate.of(2026, 1, 12))).isTrue();    // Reyes, corrido al lunes
        assertThat(DiasHabiles.festivo(LocalDate.of(2026, 1, 6))).isFalse();
        // Del lunes 14 de diciembre: Navidad, Año Nuevo y Reyes (11 de enero de 2027) no cuentan.
        assertThat(DiasHabiles.sumar(LocalDate.of(2026, 12, 14), 15)).isEqualTo(LocalDate.of(2027, 1, 6));
    }

    @Test
    void elDocumentoDejaLaIdentidadEnBlancoYNoDiceQueSeRadico() {
        for (Ruta r : Ruta.values()) {
            String d = Documento.redactar(new Documento.Datos(r, "KC-0000-0001", "Alcaldía Ejemplo", "Pereira", "Agua",
                    "No llegó nada.", "Que me digan cuándo llega.", false));
            assertThat(d).contains("No llegó nada.", "Que me digan cuándo llega.", "Nombre: ____", "no reemplaza a un abogado")
                    .doesNotContain("radicamos", "fue radicad");
        }
    }
}
