package org.ikigaidigital.e2e;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.SimpleResponse;
import org.ikigaidigital.adapter.in.web.api.model.TimeDepositDto;
import org.ikigaidigital.adapter.in.web.api.model.WithdrawalDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.tuple;

class TimeDepositApiIT extends ApiTestSupport {

    private static final OpenApiInteractionValidator CONTRACT =
            OpenApiInteractionValidator.createForSpecificationUrl("openapi/time-deposits.yaml").build();

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void getReturnsEveryDepositWithItsWithdrawalsInTheContractShape() throws Exception {
        insertDeposit(1, "basic", "1234567.00", 45);
        insertDeposit(2, "student", "5000.50", 200);
        insertWithdrawal(1, 1, "500.00", LocalDate.of(2024, 3, 15));
        insertWithdrawal(2, 1, "250.50", LocalDate.of(2024, 6, 1));

        ResponseEntity<String> response = getAllTimeDeposits();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertConformsToContract("/time-deposits", Request.Method.GET, response);
        JSONAssert.assertEquals("""
                [
                  {"id": 1, "planType": "basic", "balance": 1234567.00, "days": 45, "withdrawals": [
                    {"id": 1, "amount": 500.00, "date": "2024-03-15"},
                    {"id": 2, "amount": 250.50, "date": "2024-06-01"}
                  ]},
                  {"id": 2, "planType": "student", "balance": 5000.50, "days": 200, "withdrawals": []}
                ]""", response.getBody(), JSONCompareMode.STRICT);
        assertThat(response.getBody())
                .as("money keeps two fraction digits on the wire")
                .contains("\"balance\":1234567.00", "\"amount\":500.00", "\"balance\":5000.50");
    }

    /**
     * The GET body is streamed page by page (page size 100 in these tests): it must be one valid JSON
     * array, in id order, with every withdrawal attached to its own deposit across page boundaries.
     */
    @ParameterizedTest(name = "{0} deposits")
    @ValueSource(ints = {0, 1, 100, 101, 250})
    void getStreamsOneValidArrayWithEachWithdrawalOnItsOwnDepositAcrossPageBoundaries(int deposits) throws Exception {
        for (int id = 1; id <= deposits; id++) {
            insertDeposit(id, "basic", "100.00", 10);
            if (id % 3 != 0) {
                insertWithdrawal(id, id, id + ".50", LocalDate.of(2024, 1, 1));
            }
        }

        ResponseEntity<String> response = getAllTimeDeposits();

        assertConformsToContract("/time-deposits", Request.Method.GET, response);
        List<TimeDepositDto> body = parse(response.getBody());
        assertThat(body).extracting(TimeDepositDto::getId)
                .containsExactlyElementsOf(IntStream.rangeClosed(1, deposits).boxed().toList());
        assertThat(body).allSatisfy(deposit -> assertThat(deposit.getWithdrawals())
                .extracting(WithdrawalDto::getId, WithdrawalDto::getAmount)
                .containsExactlyElementsOf(deposit.getId() % 3 == 0
                        ? List.of()
                        : List.of(tuple(deposit.getId(), new BigDecimal(deposit.getId() + ".50")))));
    }

    @Test
    void postCreditsOneMonthOfInterestThenGetShowsTheNewBalancesInCents() throws Exception {
        insertDeposit(1, "basic", "1000.00", 31);
        insertDeposit(2, "student", "1000.00", 366);
        insertDeposit(3, "premium", "1000.00", 46);
        insertDeposit(4, "premium", "1000.00", 45);
        insertDeposit(5, "gold", "1000.00", 100);
        insertDeposit(6, "basic", "6.02", 100);
        insertDeposit(7, "student", "1000.00", 31);
        insertWithdrawal(1, 1, "10.00", LocalDate.of(2024, 1, 1));

        ResponseEntity<Void> post = updateAllBalances();

        assertThat(post.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertConformsToContract("/time-deposits/balance-updates", Request.Method.POST, post);
        List<TimeDepositDto> deposits = parse(getAllTimeDeposits().getBody());
        assertThat(deposits).extracting(TimeDepositDto::getBalance).containsExactly(
                new BigDecimal("1000.83"),
                new BigDecimal("1000.00"),
                new BigDecimal("1004.17"),
                new BigDecimal("1000.00"),
                new BigDecimal("1000.00"),
                new BigDecimal("6.03"),
                new BigDecimal("1002.50"));
        assertThat(deposits.get(0).getWithdrawals())
                .as("withdrawals are informational and unchanged by the posting")
                .containsExactly(new WithdrawalDto(1, new BigDecimal("10.00"), LocalDate.of(2024, 1, 1)));
    }

    @Test
    void moneyIsExactToTheCentThroughThePostingTheDatabaseAndTheJson() throws Exception {
        insertDeposit(1, "basic", "0.10", 31);
        insertDeposit(2, "student", "0.20", 100);
        insertDeposit(3, "premium", "0.30", 100);
        insertDeposit(4, "premium", "1.37", 100);
        insertDeposit(5, "basic", "1234567.89", 31);
        insertDeposit(6, "basic", "9000000000000.00", 31);
        insertDeposit(7, "gold", "9999999999999.99", 100);
        insertDeposit(8, "premium", "9999999999999.99", 30);
        // just below the 1e13 limit, with interest: 9876543210987.65 * 0.05 / 12 = 41152263379.1152... -> .12
        insertDeposit(9, "premium", "9876543210987.65", 100);

        updateAllBalances();

        String json = getAllTimeDeposits().getBody();
        assertThat(parse(json)).extracting(TimeDepositDto::getBalance).containsExactly(
                new BigDecimal("0.10"),
                new BigDecimal("0.20"),
                new BigDecimal("0.30"),
                new BigDecimal("1.38"),
                new BigDecimal("1235596.70"),
                new BigDecimal("9007500000000.00"),
                new BigDecimal("9999999999999.99"),
                new BigDecimal("9999999999999.99"),
                new BigDecimal("9917695474366.77"));
        assertThat(json).contains("\"balance\":0.10", "\"balance\":1235596.70", "\"balance\":9999999999999.99");
        assertThat(storedBalances()).isEqualTo(parse(json).stream().map(TimeDepositDto::getBalance).toList());
    }

    @Test
    void theSchemaRejectsBalancesOutsideTheExactPostingRange() {
        insertDeposit(1, "basic", "9999999999999.99", 31);

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.sql("UPDATE time_deposits SET balance = 10000000000000.00 WHERE id = 1").update())
                .withMessageContaining("time_deposits_balance_exact_in_double");
    }

    @Test
    void aPostingThatWouldLeaveTheExactRangeInALaterChunkIsRejectedAsAWhole() {
        for (int id = 1; id <= 149; id++) {
            insertDeposit(id, "basic", "1000.00", 31);
        }
        insertDeposit(150, "basic", "9999999999999.99", 31);

        assertThatExceptionOfType(HttpServerErrorException.class).isThrownBy(this::updateAllBalances);

        assertThat(storedBalances()).hasSize(150)
                .as("chunk 1 (ids 1-100) was written before chunk 2 failed, and was rolled back")
                .containsOnly(new BigDecimal("1000.00"), new BigDecimal("9999999999999.99"));
    }

    @Test
    void eachPostIsANewInterestRunSoTwoPostsCreditTwice() {
        insertDeposit(1, "basic", "1000.00", 31);

        updateAllBalances();
        updateAllBalances();

        assertThat(storedBalances()).containsExactly(new BigDecimal("1001.66"));
    }

    /**
     * Every handler the application registers, not just ours, so a new controller anywhere fails this test.
     * Assumption: the springdoc routes (Swagger UI and its API docs) and Spring Boot's /error page are
     * documentation and framework plumbing, not business endpoints.
     */
    @Test
    void theApplicationExposesExactlyTwoEndpoints() {
        assertThat(handlerMapping.getHandlerMethods().entrySet())
                .extracting(e -> e.getValue().getBeanType().getSimpleName() + " " + e.getKey())
                .containsExactlyInAnyOrder(
                        "TimeDepositController {GET [/time-deposits], produces [application/json]}",
                        "TimeDepositController {POST [/time-deposits/balance-updates]}",
                        "SwaggerWelcomeWebMvc {GET [/swagger-ui.html]}",
                        "SwaggerConfigResource {GET [/v3/api-docs/swagger-config], produces [application/json]}",
                        "OpenApiWebMvcResource {GET [/v3/api-docs], produces [application/json]}",
                        "OpenApiWebMvcResource {GET [/v3/api-docs.yaml], produces [application/vnd.oai.openapi]}",
                        "BasicErrorController { [/error]}",
                        "BasicErrorController { [/error], produces [text/html]}");
    }

    @Test
    void swaggerUiServesTheHandWrittenContract() {
        assertThat(http.get().uri("/swagger-ui/index.html").retrieve().toEntity(String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(http.get().uri("/v3/api-docs/swagger-config").retrieve().body(String.class))
                .contains("\"url\":\"/openapi/time-deposits.yaml\"");
        assertThat(http.get().uri("/v3/api-docs").retrieve().body(String.class))
                .as("springdoc's document is the hand-written contract, not one derived from the code")
                .contains("\"operationId\":\"getAllTimeDeposits\"", "\"operationId\":\"updateAllBalances\"",
                        "\"$ref\":\"#/components/schemas/TimeDepositList\"")
                .doesNotContain("TimeDepositJsonArray");
        assertThat(http.get().uri("/openapi/time-deposits.yaml").retrieve().body(String.class))
                .contains("operationId: getAllTimeDeposits", "operationId: updateAllBalances");
    }

    private static void assertConformsToContract(String path, Request.Method method, ResponseEntity<?> response) {
        SimpleResponse.Builder contractResponse = SimpleResponse.Builder.status(response.getStatusCode().value());
        if (response.getBody() != null) {
            contractResponse.withContentType("application/json").withBody(response.getBody().toString());
        }
        assertThat(CONTRACT.validateResponse(path, method, contractResponse.build()).getMessages())
                .as("violations of time-deposits.yaml")
                .isEmpty();
    }
}
