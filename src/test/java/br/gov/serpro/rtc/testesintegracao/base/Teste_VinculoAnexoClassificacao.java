/*
 * Versão de Homologação/Testes
 */
package br.gov.serpro.rtc.testesintegracao.base;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * Vínculo entre NCM ou NBS aplicável e o item de anexo da LC 214/2025: o item apontado por
 * {@code NCMA_ANXO_ID} ou {@code NBSA_ANXO_ID} tem de existir e pertencer ao anexo da
 * classificação tributária ({@code ANXO_NUMERO} em romanos igual a {@code CLTR_ANEXO}).
 * <p>
 * A regra não confere se o item é o certo dentro do anexo, só se o anexo é o da classificação. Os
 * vínculos que já a violam na base ficam em {@link #CONHECIDOS_NBS} e {@link #CONHECIDOS_NCM}; um
 * vínculo novo reprova o teste, e um corrigido também, para que a lista seja atualizada.
 */
@SpringBootTest
@TestPropertySource(locations = "classpath:application-testes.yml")
@ActiveProfiles("testes")
@DisplayName("Vínculo entre NCM/NBS aplicável e item de anexo")
class Teste_VinculoAnexoClassificacao {

    private record Vinculo(long id, String numeroAnexo, String anexoClassificacao) {
    }

    private static final String ORFAO = "item de anexo inexistente";
    private static final String OUTRO_ANEXO = "item de outro anexo";

    /** Vínculos de NBS fora do anexo da classificação na base V0074 (ReceitaFederal#19). */
    private static final Map<Long, String> CONHECIDOS_NBS = conhecidos(
            1, 9, 35, 38, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 91, 92, 93, 94, 95);

    /** NCM 2303.30.00 e 2303.20.00, da classificação 200038 (Anexo IX), apontam para o Anexo X, item 11. */
    private static final Map<Long, String> CONHECIDOS_NCM = conhecidos(997, 998);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("NBS aplicável aponta para item do anexo da classificação")
    void nbsAplicavel() {
        assertThat(divergencias(vinculos("NBS_APLICAVEL", "NBSA"))).isEqualTo(CONHECIDOS_NBS);
    }

    @Test
    @DisplayName("NCM aplicável aponta para item do anexo da classificação")
    void ncmAplicavel() {
        assertThat(divergencias(vinculos("NCM_APLICAVEL", "NCMA"))).isEqualTo(CONHECIDOS_NCM);
    }

    @Test
    @DisplayName("Vínculo válido, órfão e de outro anexo")
    void casosSinteticos() {
        final List<Vinculo> vinculos = List.of(
                new Vinculo(1, "II", "2"),
                new Vinculo(2, null, "2"),
                new Vinculo(3, "IX", "2"),
                new Vinculo(4, "X", "9"),
                new Vinculo(5, "IX", "9"),
                new Vinculo(6, "XIII", "13"),
                new Vinculo(7, "XIII", null));
        assertThat(divergencias(vinculos)).containsOnly(
                entry(2L, ORFAO), entry(3L, OUTRO_ANEXO), entry(4L, OUTRO_ANEXO), entry(7L, OUTRO_ANEXO));
    }

    private List<Vinculo> vinculos(String tabela, String prefixo) {
        final String sql = """
                SELECT x.%2$s_ID, a.ANXO_NUMERO, c.CLTR_ANEXO
                FROM %1$s x
                JOIN CLASSIFICACAO_TRIBUTARIA c ON c.CLTR_ID = x.%2$s_CLTR_ID
                LEFT JOIN ANEXO a ON a.ANXO_ID = x.%2$s_ANXO_ID
                WHERE x.%2$s_ANXO_ID IS NOT NULL
                """.formatted(tabela, prefixo);
        return jdbcTemplate.query(sql, (rs, i) -> new Vinculo(rs.getLong(1), rs.getString(2), rs.getString(3)));
    }

    private static Map<Long, String> divergencias(List<Vinculo> vinculos) {
        final Map<Long, String> divergencias = new TreeMap<>();
        for (Vinculo v : vinculos) {
            if (v.numeroAnexo() == null) {
                divergencias.put(v.id(), ORFAO);
            } else if (v.anexoClassificacao() == null
                    || !String.valueOf(romanoParaInteiro(v.numeroAnexo())).equals(v.anexoClassificacao().strip())) {
                divergencias.put(v.id(), OUTRO_ANEXO);
            }
        }
        return divergencias;
    }

    private static int romanoParaInteiro(String romano) {
        int total = 0;
        int anterior = 0;
        for (int i = romano.length() - 1; i >= 0; i--) {
            final int valor = switch (romano.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                default -> throw new IllegalArgumentException("Número de anexo inválido: " + romano);
            };
            total += valor < anterior ? -valor : valor;
            anterior = Math.max(anterior, valor);
        }
        return total;
    }

    private static Map<Long, String> conhecidos(long... ids) {
        final Map<Long, String> conhecidos = new TreeMap<>();
        for (long id : ids) {
            conhecidos.put(id, OUTRO_ANEXO);
        }
        return conhecidos;
    }
}
