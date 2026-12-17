/*
 * Versão de Homologação/Testes
 */
package br.gov.serpro.rtc.testesintegracao.arredondamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.StreamUtils;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Controle do {@link VerificadorInvariantesArredondamento}: uma resposta real dos casos fixos não
 * tem violações, e a mesma resposta com um único campo alterado em R$ 0,01 (ou 0,0001 na
 * alíquota) é recusada pela invariante correspondente. Cobre I1 a I4 e I7; a I6 admite até 0,04
 * por definição.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-testes.yml")
@ActiveProfiles("testes")
@DisplayName("Controle do verificador de invariantes de arredondamento")
class Teste_ControleVerificadorArredondamento {

    private static final String ITEM = "/objetos/0/tribCalc/IBSCBS/gIBSCBS";
    private static final String TOTAL = "/total/tribCalc/IBSCBSTot";
    private static final BigDecimal CENTAVO = new BigDecimal("0.01");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Respostas dos casos fixos não violam invariante")
    void respostasOriginaisSemViolacao() throws Exception {
        for (String caso : List.of("T1", "T2", "T3", "T4", "T5", "issue_total_cbs")) {
            assertThat(VerificadorInvariantesArredondamento.verificar(calcular(caso))).as(caso).isEmpty();
        }
    }

    @Test
    @DisplayName("vCBS do item com um centavo a mais viola I2 e I4")
    void centavoNoValorDoItem() throws Exception {
        final JsonNode r = calcular("T2");
        somar(r, ITEM + "/gCBS", "vCBS", CENTAVO);
        assertThat(invariantes(r)).containsExactlyInAnyOrder(
                "I2 $.objetos[0].tribCalc.IBSCBS.gIBSCBS.gCBS.vCBS",
                "I4 $.total.tribCalc.IBSCBSTot.gCBS.vCBS");
    }

    @Test
    @DisplayName("vIBS do item com um centavo a mais viola I1 e I4")
    void centavoNoVIbsDoItem() throws Exception {
        final JsonNode r = calcular("T2");
        somar(r, ITEM, "vIBS", CENTAVO);
        assertThat(invariantes(r)).containsExactlyInAnyOrder(
                "I1 $.objetos[0].tribCalc.IBSCBS.gIBSCBS.vIBS",
                "I4 $.total.tribCalc.IBSCBSTot.gIBS.vIBS");
    }

    @Test
    @DisplayName("vIBSMun do total com um centavo a menos viola I1 e I4")
    void centavoNoTotal() throws Exception {
        final JsonNode r = calcular("T2");
        somar(r, TOTAL + "/gIBS/gIBSMun", "vIBSMun", CENTAVO.negate());
        assertThat(invariantes(r)).containsExactlyInAnyOrder(
                "I1 $.total.tribCalc.IBSCBSTot.gIBS.vIBS",
                "I4 $.total.tribCalc.IBSCBSTot.gIBS.gIBSMun.vIBSMun");
    }

    @Test
    @DisplayName("Total da CBS com um centavo a mais em nota de dois itens viola I4")
    void centavoNoTotalDeVariosItens() throws Exception {
        final JsonNode r = calcular("issue_total_cbs");
        somar(r, TOTAL + "/gCBS", "vCBS", CENTAVO);
        assertThat(invariantes(r)).containsExactly("I4 $.total.tribCalc.IBSCBSTot.gCBS.vCBS");
    }

    @Test
    @DisplayName("pAliqEfet com 0,0001 a mais viola I3 e o vCBS publicado passa a violar I2")
    void decimoMilesimoNaAliquotaEfetiva() throws Exception {
        final JsonNode r = calcular("T4");
        somar(r, ITEM + "/gCBS/gRed", "pAliqEfet", new BigDecimal("0.0001"));
        assertThat(invariantes(r)).containsExactlyInAnyOrder(
                "I3 $.objetos[0].tribCalc.IBSCBS.gIBSCBS.gCBS.gRed.pAliqEfet",
                "I2 $.objetos[0].tribCalc.IBSCBS.gIBSCBS.gCBS.vCBS");
    }

    @Test
    @DisplayName("vTribCBS do detalhe da compra governamental com um centavo a mais viola I2")
    void centavoNoDetalheDaCompraGovernamental() throws Exception {
        final JsonNode r = calcular("T5");
        somar(r, ITEM + "/gTribCompraGov", "vTribCBS", CENTAVO);
        assertThat(invariantes(r)).containsExactly("I2 $.objetos[0].tribCalc.IBSCBS.gIBSCBS.gTribCompraGov.vTribCBS");
    }

    @Test
    @DisplayName("Valor monetário com três casas viola I7")
    void valorComTresCasas() throws Exception {
        final JsonNode r = calcular("T2");
        final ObjectNode gCBS = (ObjectNode) r.at(ITEM + "/gCBS");
        gCBS.put("vCBS", gCBS.get("vCBS").asString() + "0");
        assertThat(invariantes(r)).containsExactly("I7 $.objetos[0].tribCalc.IBSCBS.gIBSCBS.gCBS.vCBS");
    }

    private JsonNode calcular(String caso) throws Exception {
        final String pedido = StreamUtils.copyToString(
                new ClassPathResource("entradas/arredondamento/" + caso + ".json").getInputStream(),
                StandardCharsets.UTF_8);
        final String resposta = mockMvc.perform(post("/calculadora/regime-geral")
                .contentType(MediaType.APPLICATION_JSON)
                .content(pedido))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(resposta);
    }

    private static void somar(JsonNode raiz, String ponteiro, String campo, BigDecimal delta) {
        final ObjectNode grupo = (ObjectNode) raiz.at(ponteiro);
        final BigDecimal atual = new BigDecimal(grupo.get(campo).asString());
        grupo.put(campo, atual.add(delta).toPlainString());
    }

    private static List<String> invariantes(JsonNode resposta) {
        return VerificadorInvariantesArredondamento.verificar(resposta).stream()
                .map(v -> v.invariante() + " " + v.caminho())
                .toList();
    }
}
