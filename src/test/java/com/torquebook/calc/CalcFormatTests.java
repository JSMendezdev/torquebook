package com.torquebook.calc;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CalcFormatTests {

    private static String show(String expression) {
        return CalcFormat.format(Calculator.evaluate(expression, AngleMode.DEGREES));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '=', value = {
            "2+3*4 = 14",
            "0.1+0.2 = 0.3",            // not 0.30000000000000004
            "1/3 = 0.333333333333",
            "2/3 = 0.666666666667",
            "sin(30) = 0.5",            // not 0.49999999999999994
            "1/4 = 0.25",
            "(-)5+2 = -3",
            "0*(-)1 = 0",               // not -0
            "!10 = 3628800",
            "10^14 = 100000000000000",
            "10^15 = 1e+15",
            "10^20 = 1e+20",
            "1.5*10^20 = 1.5e+20",
            "(-)1.5*10^20 = -1.5e+20",
            "2^(-)40 = 9.09494701773e-13",
            "10^(-)9 = 0.000000001",
            "10^(-)10 = 1e-10",
            "1234567.891 = 1234567.891",
            "100 = 100",
    })
    void formats(String expression, String expected) {
        assertThat(show(expression)).as(expression).isEqualTo(expected);
    }

    @Test
    void theLargestFactorial() {
        assertThat(show("!170")).isEqualTo("7.25741561531e+306");
    }

    @Test
    void plainValues() {
        assertThat(CalcFormat.format(0)).isEqualTo("0");
        assertThat(CalcFormat.format(-0.0)).isEqualTo("0");
        assertThat(CalcFormat.format(Math.PI)).isEqualTo("3.14159265359");
    }
}
