# Calculator: inputs to try yourself

Start the demo (`./mvnw spring-boot:run`), log in with any demo account from the README, and
open **Calculator** in the menu. Type each input and compare. About five minutes.

## Answers (Radians selected)
| Type | Expect |
|---|---|
| `2+3*4` | 14 |
| `(2+3)*4` | 20 |
| `2^10` | 1024 |
| `2^3^2` | 512 |
| `!5` | 120 |
| `!10` | 3628800 |
| `cos(0)` | 1 |
| `SIN(0)` | 0 |
| `LN(E)` | 1 |
| `(-)5+2` | -3 |
| `(-)2^2` | 4 |
| `0^(0+1)` | 0 |
| `0.1+0.2` | 0.3 |
| `2*Pi` | 6.28318530718 |
| `sin(Pi)` | 0 |
| `10^20` | 1e+20 |

## Radians and degrees
| Type | Mode | Expect |
|---|---|---|
| `sin(30)` | Degrees | 0.5 |
| `sin(30)` | Radians | -0.988031624093 |
| `cos(90)` | Degrees | 0 |
| `tan(45)` | Degrees | 1 |
| `tan(90)` | Degrees | Error: tan is undefined for this angle |

## Errors (a red message, your text stays in the box, nothing is added to the history)
| Type | Expect |
|---|---|
| `1/0` | Error: division by zero. |
| `ln(0)` | Error: ln expects positive value |
| `0^0` | Undefined result for 0 raised to a non-positive power |
| `0^0+1` | Undefined result for 0 raised to a non-positive power |
| `10^400` | Error: Result too large |
| `10^300*10^300` | Error: Result too large |
| `((-)8)^0.5` | Error: Result is not a real number |
| `!2.5` | Domain Error |
| `!171` | Value too large |
| `(2+3` | missing ')' |
| `2+3)` | Missing '(' |
| `2+*3` | invalid sequence of operations |
| `2(3)` | invalid sequence of operations |
| `2+` | expression must end with a number |
| `2$3` | Unrecognized characters present in input |
| `sine(0)` | Unrecognized characters present in input |
| (nothing, or only spaces) | Enter an expression. |

## History
1. After the answers above, "Your history" lists them newest first. The oldest is number 1.
2. Each line shows the mode it was calculated in (radians or degrees).
3. None of the errors is in the list.
4. Press Reload right after a calculation: no second copy of the line appears.
5. Log out, log in as a different demo user: their history is empty; yours is not shown.
6. Log back in as the first user: your history is still there.
7. **Clear history**: the list is empty and says "No calculations yet."

# Workshop torque calculators: inputs to try yourself

On the Calculator page, follow **Workshop torque calculators**. Each result must show the
result with units, the formula, the formula with your numbers, and the sentence "The
manufacturer's specification is always the authority."

## 1. Torque unit conversion
| Torque | Unit | Expect |
|---|---|---|
| 100 | ft·lb | 135.6 N·m; 1200.0 in·lb |
| 100 | N·m | 73.8 ft·lb; 885.1 in·lb |
| 120 | in·lb | 10.0 ft·lb; 13.6 N·m |
| 1 | N·m | 0.74 ft·lb; 8.85 in·lb |
| 1 | ft·lb | 1.36 N·m; 12.0 in·lb |

## 2. Extension or crowfoot correction
| Desired | Unit | L | E | Lengths in | Expect |
|---|---|---|---|---|---|
| 100 | N·m | 300 | 50 | mm | 85.7 N·m |
| 80 | ft·lb | 18 | 2 | in | 72.0 ft·lb |
| 250 | in·lb | 10 | 2.5 | in | 200.0 in·lb |
| 100 | N·m | 400 | 400 | mm | 50.0 N·m |

The working for the first row reads: `100 N·m × 300 mm ÷ (300 mm + 50 mm) = 85.7 N·m`.

## 3. Torque multiplier
| Input | Unit | Ratio | Efficiency % | Expect |
|---|---|---|---|---|
| 100 | N·m | 4 | 90 | 360.0 N·m |
| 50 | ft·lb | 5 | 100 | 250.0 ft·lb |
| 100 | N·m | 3.5 | 85 | 297.5 N·m |
| 100 | N·m | 4 | 120 | Efficiency must be 100 percent or less. |

## 4. Torque from force and lever arm
| Force | Unit | Length | Unit | Expect |
|---|---|---|---|---|
| 50 | lbf | 18 | in | 101.7 N·m; 75.0 ft·lb; 900.0 in·lb |
| 50 | lbf | 1.5 | ft | 101.7 N·m; 75.0 ft·lb; 900.0 in·lb |
| 100 | N | 0.5 | m | 50.0 N·m; 36.9 ft·lb; 442.5 in·lb |
| 100 | N | 500 | mm | 50.0 N·m; 36.9 ft·lb; 442.5 in·lb |

## Bad input (in any number field; a red message in that calculator's section, fields keep their values)
| Type | Expect |
|---|---|
| (nothing) | ... is required. |
| `abc` | ... must be a number greater than 0, such as 85 or 85.5 ... |
| `85,5` | the same message |
| `-5` | the same message |
| `1e3` | the same message |
| `0` | ... must be greater than 0. |

## History
1. Open **Expression calculator**: "Your history" lists the torque results too, for example
   `Convert 100 ft·lb = 135.6 N·m; 1200.0 in·lb`, with `-` in the Angles column.
2. None of the bad inputs is in the list.
3. Press Reload right after a torque result: no second copy appears in the history.

# Graph: things to try yourself

On the Calculator page, follow **Graph**. Type the function after "y =" and press Draw.

| y = | x from / to | Mode | Expect to see |
|---|---|---|---|
| `x^2` | (empty) | Radians | A parabola touching 0 in the middle. Caption: "x from -10 to 10, y shown from -5 to 105. 601 points calculated." |
| `sin(x)` | 0 / 360 | Degrees | Exactly one wave: up to 1 at 90, down to -1 at 270. Caption: "y shown from -1.1 to 1.1". |
| `sin(x)` | (empty) | Radians | About three waves. |
| `1/x` | (empty) | Radians | Two separate branches, no vertical line through the middle. Caption ends "Points with no value, skipped: 1." |
| `tan(x)` | (empty) | Radians | Seven separate rising branches, no vertical lines joining them. |
| `ln(x)` | (empty) | Radians | A curve on the right half only. "Points with no value, skipped: 301." |
| `!x` | 0 / 5 | Radians | A smooth rising curve reaching 120 at x = 5 (not dots). |
| `e^x` | -2 / 2 | Radians | A curve rising to about 7.4 on the right. |

## Zoom and move
1. Draw `x^2`. Follow **Zoom in**: the boxes read -5 and 5, the caption still says 601 points.
2. **Zoom out** twice: -20 to 20.
3. **Move right**: 0 to 40. **Reset**: back to -10 to 10.
4. Press the browser's Back button: you get the previous picture (each one is its own address).

## Errors (a red message, no picture, your text stays in the boxes)
| y = | x from / to | Expect |
|---|---|---|
| `2+*x` | | Syntax Error (see help for info on syntax): invalid sequence of operations |
| `2x` | | Syntax Error (see help for info on syntax): invalid sequence of operations |
| `x!` | | Syntax Error (see help for info on syntax): invalid sequence of operations (write `!x`) |
| `(x+1` | | Syntax Error (see help for info on syntax): missing ')' |
| `y^2` | | Syntax Error (see help for info on syntax): Unrecognized characters present in input |
| `x^2` | 10 / -10 | "x from" must be less than "x to". |
| `x^2` | abc / 10 | "x from" must be a number between -999999 and 999999 ... |
| `ln(x)` | -10 / -1 | The function has no value anywhere between x = -10 and x = -1. |

## Also
- An empty "y =" box shows just the form and the help, no error.
- After drawing graphs, open **Expression calculator**: your history has no graph lines.
