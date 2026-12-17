/*
 * Versão de Homologação/Testes
 */
package br.gov.serpro.rtc.testesintegracao.base;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * Sobreposição de vigência nas tabelas da base: duas linhas com a mesma chave de negócio não podem
 * valer na mesma data. Os limites são inclusivos e o fim nulo é vigência aberta, como nas consultas
 * dos repositórios ({@code :data BETWEEN inicio AND COALESCE(fim, :data)}).
 * <p>
 * Tabelas fora da verificação:
 * <ul>
 *   <li>{@code SITUACAO_TRIBUTARIA}: os CST 000, 200 e 400 do Imposto Seletivo repetem os códigos
 *       do IBS e da CBS; a classificação é conferida por código e situação;</li>
 *   <li>{@code NCM_APLICAVEL}: a mesma NCM, classificação e item de anexo aparecem em várias linhas,
 *       uma para cada exceção em {@code EXCECAO_NCM_APLICAVEL};</li>
 *   <li>{@code ALIQUOTA_AD_VALOREM}: as linhas são referenciadas pelo identificador; a vigência por
 *       NCM é conferida em {@code ALIQUOTA_AD_VALOREM_PRODUTO}.</li>
 * </ul>
 * As sobreposições já existentes na base ficam em {@link #CONHECIDAS}. Uma sobreposição nova
 * reprova o teste, e uma corrigida também, para que a lista seja atualizada.
 */
@SpringBootTest
@TestPropertySource(locations = "classpath:application-testes.yml")
@ActiveProfiles("testes")
@DisplayName("Sobreposição de vigência nas tabelas da base")
class Teste_SobreposicaoVigencia {

    private record Chave(String tabela, String id, String prefixo, List<String> colunas) {
    }

    private static final List<Chave> CHAVES = List.of(
            new Chave("CLASSIFICACAO_TRIBUTARIA", "CLTR_ID", "CLTR", List.of("CLTR_CD", "CLTR_SITR_ID")),
            new Chave("INDICADOR_OPERACAO_IBS_CBS", "IOIC_ID", "IOIC", List.of("IOIC_CD")),
            new Chave("TIPO_DFE", "TPDF_ID", "TPDF", List.of("TPDF_SIGLA")),
            new Chave("ANEXO", "ANXO_ID", "ANXO", List.of("ANXO_NUMERO", "ANXO_NUMERO_ITEM")),
            new Chave("PERCENTUAL_REDUCAO", "PERE_ID", "PERE", List.of("PERE_CLTR_ID", "PERE_TBTO_ID")),
            new Chave("TRATAMENTO_CLASSIFICACAO", "TRCL_ID", "TRCL", List.of("TRCL_CLTR_ID")),
            new Chave("FUNDAMENTACAO_CLASSIFICACAO", "FDCL_ID", "FDCL", List.of("FDCL_CLTR_ID", "FDCL_FDLG_ID")),
            new Chave("TIPO_DFE_CLASSIFICACAO", "TDCL_ID", "TDCL", List.of("TDCL_CLTR_ID", "TDCL_TPDF_ID")),
            new Chave("TRIBUTO_SITUACAO_TRIBUTARIA", "TRST_ID", "TRST", List.of("TRST_SITR_ID", "TRST_TBTO_ID")),
            new Chave("ATOR_CLASSIFICACAO", "ATCL_ID", "ATCL", List.of("ATCL_CLTR_ID", "ATCL_ATOR_ID", "ATCL_IN_PAPEL")),
            new Chave("NBS_APLICAVEL", "NBSA_ID", "NBSA", List.of("NBSA_NBS_CD", "NBSA_CLTR_ID", "NBSA_ANXO_ID")),
            new Chave("EXCECAO_NCM_APLICAVEL", "ENCM_ID", "ENCM", List.of("ENCM_NCM_CD", "ENCM_NCMA_ID")),
            new Chave("CLASSIF_NBS_INDOP_LC", "CNIL_ID", "CNIL", List.of("CNIL_NBS_CD", "CNIL_LSLC_CD", "CNIL_IOIC_ID",
                    "CNIL_CLTR_ID", "CNIL_IN_PS_ONEROSA", "CNIL_IN_ADQ_EXTERIOR")),
            new Chave("ALIQUOTA_REFERENCIA", "ALRE_ID", "ALRE", List.of("ALRE_TBTO_ID")),
            new Chave("ALIQUOTA_AD_VALOREM_PRODUTO", "AAVP_ID", "AAVP", List.of("AAVP_NCM_CD")),
            new Chave("ALIQUOTA_AD_REM_PRODUTO", "AARP_ID", "AARP", List.of("AARP_NCM_CD")),
            new Chave("REDUTOR_COMPRA_GOVERNAMENTAL", "RCGO_ID", "RCGO", List.of()),
            new Chave("TRANSFERENCIA_CBS_ENTE_GOV", "TCEG_ID", "TCEG", List.of()),
            new Chave("TRANSICAO_ALIQUOTA_COMPRA_GOV_SIMPLES_NACIONAL", "TACG_ID", "TACG", List.of()),
            new Chave("TIPO_DFE_ATIVIDADE_SIMPLES_NACIONAL", "TDAS_ID", "TDAS", List.of("TDAS_ATSN_ID", "TDAS_TPDF_ID")),
            new Chave("TIPO_DFE_CALCULO_SIMPLES_NACIONAL", "TDCS_ID", "TDCS", List.of("TDCS_TPDF_ID")));

    /** Sobreposições presentes na base V0074: linhas repetidas, com todos os campos iguais. */
    private static final Set<String> CONHECIDAS = Set.of(
            "CLASSIF_NBS_INDOP_LC 2459-2461",
            "CLASSIF_NBS_INDOP_LC 2460-2462",
            "CLASSIF_NBS_INDOP_LC 2966-2967",
            "CLASSIF_NBS_INDOP_LC 2968-2969",
            "CLASSIF_NBS_INDOP_LC 2970-2971",
            "EXCECAO_NCM_APLICAVEL 63-68",
            "EXCECAO_NCM_APLICAVEL 64-69",
            "EXCECAO_NCM_APLICAVEL 65-70",
            "NBS_APLICAVEL 107-108",
            "NBS_APLICAVEL 107-112",
            "NBS_APLICAVEL 108-112",
            "NBS_APLICAVEL 110-113",
            "NBS_APLICAVEL 115-116");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Nenhuma sobreposição além das conhecidas")
    void semSobreposicaoNova() {
        final Set<String> encontradas = CHAVES.stream()
                .flatMap(chave -> sobreposicoes(jdbcTemplate, chave))
                .collect(Collectors.toCollection(TreeSet::new));
        assertThat(encontradas).containsExactlyInAnyOrderElementsOf(CONHECIDAS);
    }

    @Test
    @DisplayName("Limites inclusivos, fim nulo e chave de negócio")
    void casosDeFronteira() {
        final JdbcTemplate memoria = new JdbcTemplate(new SingleConnectionDataSource("jdbc:sqlite::memory:", true));
        memoria.execute("CREATE TABLE T (T_ID INTEGER, T_CD TEXT, T_INICIO_VIGENCIA TEXT, T_FIM_VIGENCIA TEXT)");
        memoria.update("""
                INSERT INTO T VALUES
                (1, 'consecutivas', '2026-01-01', '2026-12-06'),
                (2, 'consecutivas', '2026-12-07', NULL),
                (3, 'um dia', '2026-01-01', '2026-12-07'),
                (4, 'um dia', '2026-12-07', NULL),
                (5, 'aberta', '2026-01-01', NULL),
                (6, 'aberta', '2030-01-01', '2030-12-31'),
                (7, 'contexto A', '2026-01-01', NULL),
                (8, 'contexto B', '2026-01-01', NULL)
                """);
        final Chave chave = new Chave("T", "T_ID", "T", List.of("T_CD"));
        assertThat(sobreposicoes(memoria, chave)).containsExactlyInAnyOrder("T 3-4", "T 5-6");
    }

    private static Stream<String> sobreposicoes(JdbcTemplate jdbc, Chave c) {
        final String mesmaChave = c.colunas().stream()
                .map(coluna -> " AND a." + coluna + " IS b." + coluna)
                .collect(Collectors.joining());
        final String inicio = c.prefixo() + "_INICIO_VIGENCIA";
        final String fim = c.prefixo() + "_FIM_VIGENCIA";
        final String sql = "SELECT a." + c.id() + " || '-' || b." + c.id()
                + " FROM " + c.tabela() + " a JOIN " + c.tabela() + " b ON a." + c.id() + " < b." + c.id() + mesmaChave
                + " AND a." + inicio + " <= COALESCE(b." + fim + ", '9999-12-31')"
                + " AND b." + inicio + " <= COALESCE(a." + fim + ", '9999-12-31')";
        return jdbc.queryForList(sql, String.class).stream().map(par -> c.tabela() + " " + par);
    }
}
