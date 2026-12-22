package com.torquebook.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The operations called directly, without the parser. */
class CalcMathTests {

    @Test
    void power() {
        assertThat(CalcMath.power(2, 10)).isEqualTo(1024);
        assertThat(CalcMath.power(-2, 3)).isEqualTo(-8);
        assertThat(CalcMath.power(-2, -2)).isEqualTo(0.25);
        assertThat(CalcMath.power(4, 0.5)).isEqualTo(2);
        assertThat(CalcMath.power(5, 0)).isEqualTo(1);
        assertThat(CalcMath.power(0, 3)).isZero();
    }

    @Test
    void powerErrors() {
        assertThatThrownBy(() -> CalcMath.power(0, 0)).isInstanceOf(CalcException.class)
                .hasMessage("Undefined result for 0 raised to a non-positive power");
        assertThatThrownBy(() -> CalcMath.power(0, -2)).isInstanceOf(CalcException.class)
                .hasMessage("Undefined result for 0 raised to a non-positive power");
        assertThatThrownBy(() -> CalcMath.power(10, 400)).isInstanceOf(CalcException.class)
                .hasMessage("Error: Result too large");
        assertThatThrownBy(() -> CalcMath.power(-10, 401)).isInstanceOf(CalcException.class)
                .hasMessage("Error: Result too large");
        assertThatThrownBy(() -> CalcMath.power(-8, 0.5)).isInstanceOf(CalcException.class)
                .hasMessage("Error: Result is not a real number");
    }

    @Test
    void infinityAndNaNNeverLeaveTheMathLayer() {
        assertThatThrownBy(() -> CalcMath.add(Double.MAX_VALUE, Double.MAX_VALUE))
                .isInstanceOf(CalcException.class).hasMessage("Error: Result too large");
        assertThatThrownBy(() -> CalcMath.subtract(-Double.MAX_VALUE, Double.MAX_VALUE))
                .isInstanceOf(CalcException.class).hasMessage("Error: Result too large");
        assertThatThrownBy(() -> CalcMath.multiply(1e200, 1e200))
                .isInstanceOf(CalcException.class).hasMessage("Error: Result too large");
        assertThatThrownBy(() -> CalcMath.divide(1e300, 1e-300))
                .isInstanceOf(CalcException.class).hasMessage("Error: Result too large");
        assertThatThrownBy(() -> CalcMath.finite(Double.NaN))
                .isInstanceOf(CalcException.class).hasMessage("Error: Result is not a real number");
    }

    @Test
    void factorialLimitIsTheLargestADoubleCanHold() {
        assertThat(CalcMath.factorial(170)).isFinite();
        assertThatThrownBy(() -> CalcMath.factorial(171)).isInstanceOf(CalcException.class)
                .hasMessage("Value too large");
    }
}
