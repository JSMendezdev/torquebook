package com.torquebook.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The workshop torque calculators, without the web page. */
class TorqueCalculatorsTests {

    private static final String NM = "NEWTON_METRE", FT = "FOOT_POUND", IN = "INCH_POUND";

    // ---- the constants agree with the owner's figures ----

    @Test
    void theConstantsRoundToTheFiguresInTheRequirement() {
        // 1 ft·lb = 1.35582 N·m
        assertThat(TorqueCalculators.NM_PER_FT_LB.setScale(5, RoundingMode.HALF_UP)).isEqualTo(new BigDecimal("1.35582"));
        // 1 N·m = 8.8507 in·lb
        BigDecimal inLbPerNm = TorqueCalculators.to(BigDecimal.ONE, TorqueUnit.NEWTON_METRE, TorqueUnit.INCH_POUND);
        assertThat(inLbPerNm.setScale(4, RoundingMode.HALF_UP)).isEqualTo(new BigDecimal("8.8507"));
        // and with the definitions: 1 lbf = 4.4482216152605 N, 1 ft = 0.3048 m
        BigDecimal exact = new BigDecimal("4.4482216152605").multiply(new BigDecimal("0.3048"));
        assertThat(TorqueCalculators.NM_PER_FT_LB).isEqualTo(exact.round(new MathContext(11)));
    }

    // ---- 1. conversion ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "100 | FOOT_POUND   | 135.6 N·m; 1200.0 in·lb",
            "1   | FOOT_POUND   | 1.36 N·m; 12.0 in·lb",
            "100 | NEWTON_METRE | 73.8 ft·lb; 885.1 in·lb",
            "1   | NEWTON_METRE | 0.74 ft·lb; 8.85 in·lb",
            "135.5818 | NEWTON_METRE | 100.0 ft·lb; 1200.0 in·lb",
            "120 | INCH_POUND   | 10.0 ft·lb; 13.6 N·m",
            "12  | INCH_POUND   | 1.00 ft·lb; 1.36 N·m",
            "89  | INCH_POUND   | 7.42 ft·lb; 10.1 N·m",
            "0.5 | FOOT_POUND   | 0.68 N·m; 6.00 in·lb",
            "999999.9999 | FOOT_POUND | 1355817.9 N·m; 12000000.0 in·lb",
    })
    void converts(String value, String unit, String expected) {
        assertThat(TorqueCalculators.convert(value, unit).answer()).isEqualTo(expected);
    }

    @Test
    void conversionShowsItsFormulaAndWorking() {
        TorqueResult r = TorqueCalculators.convert("100", FT);
        assertThat(r.section()).isEqualTo("convert");
        assertThat(r.formula()).isEqualTo("1 ft·lb = 1.3558179483 N·m and 1 ft·lb = 12 in·lb");
        assertThat(r.working()).containsExactly("100 ft·lb × 1.3558179483 = 135.6 N·m", "100 ft·lb × 12 = 1200.0 in·lb");
        assertThat(r.historyExpression()).isEqualTo("Convert 100 ft·lb");
        assertThat(r.historyResult()).isEqualTo("135.6 N·m; 1200.0 in·lb");
        assertThat(TorqueCalculators.convert("100", NM).working())
                .containsExactly("100 N·m ÷ 1.3558179483 = 73.8 ft·lb", "100 N·m ÷ 1.3558179483 × 12 = 885.1 in·lb");
        assertThat(TorqueCalculators.convert("120", IN).working())
                .containsExactly("120 in·lb ÷ 12 = 10.0 ft·lb", "120 in·lb ÷ 12 × 1.3558179483 = 13.6 N·m");
    }

    @Test
    void footPoundsToInchPoundsIsExactlyTimesTwelve() {
        assertThat(TorqueCalculators.to(new BigDecimal("33.3333"), TorqueUnit.FOOT_POUND, TorqueUnit.INCH_POUND))
                .isEqualByComparingTo("399.9996");
        assertThat(TorqueCalculators.to(new BigDecimal("7"), TorqueUnit.FOOT_POUND, TorqueUnit.FOOT_POUND))
                .isEqualByComparingTo("7");
    }

    // ---- 2. extension ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "100 | NEWTON_METRE | 300 | 50  | MILLIMETRE | 85.7 N·m",
            "80  | FOOT_POUND   | 18  | 2   | INCH       | 72.0 ft·lb",
            "250 | INCH_POUND   | 10  | 2.5 | INCH       | 200.0 in·lb",
            "100 | NEWTON_METRE | 0.3 | 0.05 | METRE     | 85.7 N·m",   // only the ratio of the lengths matters
            "100 | NEWTON_METRE | 400 | 400 | MILLIMETRE | 50.0 N·m",
            "9   | NEWTON_METRE | 300 | 30  | MILLIMETRE | 8.18 N·m",
    })
    void extensionCorrection(String torque, String unit, String l, String e, String lengthUnit, String expected) {
        assertThat(TorqueCalculators.extension(torque, unit, l, e, lengthUnit).answer()).isEqualTo(expected);
    }

    @Test
    void extensionShowsItsFormulaAndWorking() {
        TorqueResult r = TorqueCalculators.extension("100", NM, "300", "50", "MILLIMETRE");
        assertThat(r.formula()).isEqualTo("wrench setting = desired torque × L ÷ (L + E)");
        assertThat(r.working()).containsExactly("100 N·m × 300 mm ÷ (300 mm + 50 mm) = 85.7 N·m");
        assertThat(r.historyExpression()).isEqualTo("Extension: 100 N·m × 300 mm ÷ (300 mm + 50 mm)");
        assertThat(r.historyResult()).isEqualTo("85.7 N·m");
    }

    @Test
    void theSettingIsAlwaysBelowTheDesiredTorque() {
        for (String e : new String[] {"0.0001", "1", "50", "300", "999999"}) {
            String answer = TorqueCalculators.extension("100", NM, "300", e, "MILLIMETRE").answer();
            assertThat(new BigDecimal(answer.replace(" N·m", ""))).as(e).isLessThanOrEqualTo(new BigDecimal("100.0"));
        }
    }

    // ---- 3. multiplier ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "100 | NEWTON_METRE | 4    | 90   | 360.0 N·m",
            "50  | FOOT_POUND   | 5    | 100  | 250.0 ft·lb",
            "100 | NEWTON_METRE | 3.5  | 85   | 297.5 N·m",
            "60  | FOOT_POUND   | 13.6 | 92.5 | 754.8 ft·lb",
            "10.05 | NEWTON_METRE | 1  | 100  | 10.1 N·m",     // halves round up
            "9.995 | NEWTON_METRE | 1  | 100  | 10.0 N·m",     // crosses 10: one decimal, not 10.00
            "9.994 | NEWTON_METRE | 1  | 100  | 9.99 N·m",
            "8.565 | NEWTON_METRE | 1  | 100  | 8.57 N·m",
    })
    void multiplier(String input, String unit, String ratio, String efficiency, String expected) {
        assertThat(TorqueCalculators.multiplier(input, unit, ratio, efficiency).answer()).isEqualTo(expected);
    }

    @Test
    void multiplierShowsItsFormulaAndWorking() {
        TorqueResult r = TorqueCalculators.multiplier("100", NM, "4", "90");
        assertThat(r.formula()).isEqualTo("output torque = input torque × ratio × efficiency");
        assertThat(r.working()).containsExactly("100 N·m × 4 × 0.9 = 360.0 N·m");
        assertThat(r.historyExpression()).isEqualTo("Multiplier: 100 N·m × 4 × 0.9");
    }

    @ParameterizedTest
    @ValueSource(strings = {"100.0001", "101", "150", "1000"})
    void efficiencyAbove100PercentIsRefused(String efficiency) {
        assertThatThrownBy(() -> TorqueCalculators.multiplier("100", NM, "4", efficiency))
                .isInstanceOf(CalcException.class).hasMessage("Efficiency must be 100 percent or less.");
    }

    // ---- 4. force and lever arm ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "100 | NEWTON      | 0.5 | METRE      | 50.0 N·m; 36.9 ft·lb; 442.5 in·lb",
            "100 | NEWTON      | 500 | MILLIMETRE | 50.0 N·m; 36.9 ft·lb; 442.5 in·lb",
            "50  | POUND_FORCE | 18  | INCH       | 101.7 N·m; 75.0 ft·lb; 900.0 in·lb",
            "50  | POUND_FORCE | 1.5 | FOOT       | 101.7 N·m; 75.0 ft·lb; 900.0 in·lb",
            "1   | POUND_FORCE | 1   | FOOT       | 1.36 N·m; 1.00 ft·lb; 12.0 in·lb",
            "1   | NEWTON      | 1   | METRE      | 1.00 N·m; 0.74 ft·lb; 8.85 in·lb",
    })
    void forceTimesLeverArm(String force, String forceUnit, String length, String lengthUnit, String expected) {
        assertThat(TorqueCalculators.lever(force, forceUnit, length, lengthUnit).answer()).isEqualTo(expected);
    }

    @Test
    void leverShowsItsFormulaAndWorking() {
        TorqueResult r = TorqueCalculators.lever("50", "POUND_FORCE", "18", "INCH");
        assertThat(r.formula()).startsWith("torque = force × lever arm length");
        assertThat(r.working()).containsExactly("50 lbf × 18 in = 101.7 N·m = 75.0 ft·lb = 900.0 in·lb");
        assertThat(r.historyExpression()).isEqualTo("Force × lever arm: 50 lbf × 18 in");
    }

    @Test
    void aResultTooSmallToShowIsAnErrorNotZero() {
        assertThatThrownBy(() -> TorqueCalculators.lever("0.0001", "NEWTON", "0.0001", "MILLIMETRE"))
                .isInstanceOf(CalcException.class).hasMessage("Error: Result is smaller than 0.01 N·m");
        assertThatThrownBy(() -> TorqueCalculators.convert("0.001", IN))
                .isInstanceOf(CalcException.class).hasMessageStartingWith("Error: Result is smaller than 0.01");
    }

    // ---- number fields: trim, empty, not a number, zero, negative, too long ----

    @Test
    void trimsSpacesAndAcceptsPlainDecimals() {
        assertThat(TorqueCalculators.positive("  85.5 ", "Torque")).isEqualByComparingTo("85.5");
        assertThat(TorqueCalculators.positive(" 85 ", "Torque")).isEqualByComparingTo("85");
        assertThat(TorqueCalculators.positive(".25", "Torque")).isEqualByComparingTo("0.25");
        assertThat(TorqueCalculators.positive("007", "Torque")).isEqualByComparingTo("7");
        assertThat(TorqueCalculators.positive("999999.9999", "Torque")).isEqualByComparingTo("999999.9999");
        assertThat(TorqueCalculators.convert("85.50", FT).working().get(0)).startsWith("85.5 ft·lb ×");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "    ", "\t", "\n", " "})
    void anEmptyFieldIsRequired(String raw) {
        assertThatThrownBy(() -> TorqueCalculators.positive(raw, "Torque"))
                .isInstanceOf(CalcException.class).hasMessage("Torque is required.");
        assertThatThrownBy(() -> TorqueCalculators.positive(null, "Ratio"))
                .isInstanceOf(CalcException.class).hasMessage("Ratio is required.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "85,5", "1e3", "-5", "+5", "8 5", "85.", "85.5.5", "1/2", "85 N·m", "0x10",
            "NaN", "Infinity", "٣", "1234567", "1.23456", "85.55555", "<b>1</b>"})
    void anythingThatIsNotAPlainNumberIsRefused(String raw) {
        assertThatThrownBy(() -> TorqueCalculators.positive(raw, "Torque")).as(raw)
                .isInstanceOf(CalcException.class).hasMessageStartingWith("Torque must be a number greater than 0");
    }

    @Test
    void aVeryLongEntryIsRefused() {
        assertThatThrownBy(() -> TorqueCalculators.positive("9".repeat(101), "Torque"))
                .isInstanceOf(CalcException.class).hasMessageStartingWith("Torque must be a number greater than 0");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.0", "0.0000", ".0", "000"})
    void zeroIsRefused(String raw) {
        assertThatThrownBy(() -> TorqueCalculators.positive(raw, "Wrench length (L)"))
                .isInstanceOf(CalcException.class).hasMessage("Wrench length (L) must be greater than 0.");
    }

    @Test
    void eachFieldIsNamedInItsMessage() {
        assertThatThrownBy(() -> TorqueCalculators.extension("", NM, "300", "50", "MILLIMETRE")).hasMessage("Desired torque is required.");
        assertThatThrownBy(() -> TorqueCalculators.extension("100", NM, "", "50", "MILLIMETRE")).hasMessage("Wrench length (L) is required.");
        assertThatThrownBy(() -> TorqueCalculators.extension("100", NM, "300", "0", "MILLIMETRE")).hasMessage("Extension length (E) must be greater than 0.");
        assertThatThrownBy(() -> TorqueCalculators.multiplier("100", NM, "", "90")).hasMessage("Ratio is required.");
        assertThatThrownBy(() -> TorqueCalculators.multiplier("100", NM, "4", "")).hasMessage("Efficiency is required.");
        assertThatThrownBy(() -> TorqueCalculators.multiplier("100", NM, "4", "0")).hasMessage("Efficiency must be greater than 0.");
        assertThatThrownBy(() -> TorqueCalculators.lever("", "NEWTON", "1", "METRE")).hasMessage("Force is required.");
        assertThatThrownBy(() -> TorqueCalculators.lever("1", "NEWTON", "", "METRE")).hasMessage("Lever arm length is required.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "N·m", "newton_metre", "KILOGRAM", "NEWTON", "<b>"})
    void anUnknownUnitIsRefused(String unit) {
        assertThatThrownBy(() -> TorqueCalculators.convert("100", unit))
                .isInstanceOf(CalcException.class).hasMessage("Choose a torque unit.");
        assertThatThrownBy(() -> TorqueCalculators.extension("100", NM, "300", "50", unit))
                .isInstanceOf(CalcException.class).hasMessage("Choose a length unit.");
        assertThatThrownBy(() -> TorqueCalculators.lever("1", unit.equals("NEWTON") ? "N" : unit, "1", "METRE"))
                .isInstanceOf(CalcException.class).hasMessage("Choose a force unit.");
        assertThatThrownBy(() -> TorqueCalculators.convert("100", null)).hasMessage("Choose a torque unit.");
    }
}
