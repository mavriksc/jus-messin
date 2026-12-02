# Structured Collatz launches from saved records

These are exact experiments with 10,000 unsigned 64-bit starting words:
640,000 bits, with 160,000 set bits (25%). Trajectory arithmetic uses the existing
mutable `CollatzInteger` LongArray solver. BigInteger is used to construct seeds,
export values, and measure sampled bit statistics, not to advance the trajectory.

## Evidence used to choose the two candidates

The saved `../bit-pattern/launch-repeated-nibble-suffix-grid.csv` has 11,520
repeated-nibble/suffix cases. Its longest first-descent delay is 181 odd steps
for `CCCC67`, with 54.17% set bits. The sparse repeated pattern `444441B` takes
117 steps, with 33.33% set bits overall and 22.22% in its middle third.
The 328 cases with 20-30% overall density have maximum first-descent delay 4
in this particular small-pattern scan. That does not exclude large sparse
launches; it means the existing data do not establish this density as optimal.

`CCCC67` has a narrow finite-width resonance: its saved neighbors `CCC67` and
`CCCCC67` take 22 and 20 steps. Simply repeating a motif more times does not
preserve its trajectory. Instead, preserve enough low bits to retain all the
observed valuations.

If a prefix removes A factors of 2, matching the source modulo 2^(A+1)
preserves the entire prefix of cancellation counts. This follows because,
after j matching steps and A_j divisions, the difference is multiplied by
3^j / 2^A_j. The extra matching bit distinguishes exactly A_j divisions
from more divisions. The test suite checks both complete inherited prefixes.

## Seeds

Both seeds have the form

```
n = 2^639999 + (2^r - 1) * 2^p + s
```

| Family | Low suffix s | Protected low bits p | Ones in launch block r | Largest middle zero gap |
|---|---|---:|---:|---:|
| record-4-gap25 | 0x444441B | 187 | 159,990 | 479,822 bits |
| record-c-gap25 | 0xCCCC67 | 288 | 159,986 | 479,726 bits |

The leading bit fixes the requested width. The low all-ones block provides
launch material, while the protected sparse suffix inherits the earlier
record's exact cancellation sequence. The middle third initially contains
no ones. The 25% density is a design constraint, not a discovered optimum.

## Measured 400,000-step windows

Steps are odd-to-odd Collatz updates `(3n+1)/2^a`. Peaks refer to these odd
states, excluding the intermediate even value `3n+1`.

| Family | First below start | Peak odd bits | First step at peak bit length | Longest consecutive a=1 run | Run starts at step | Final bits |
|---|---:|---:|---:|---:|---:|---:|
| record-4-gap25 | 117 | 732,909 | 159,679 | 159,149 | 531 | 632,754 |
| record-c-gap25 | 181 | 732,538 | 159,506 | 158,687 | 820 | 632,696 |

Both first dip below their starting values and then make their main launches.
A first-descent-only experiment would miss this behavior. Both end below their
starting bit lengths; neither was followed to 1 in this fixed window.
The run statuses `step_limit` mean the requested window ended, not evidence
of divergence or a nontrivial cycle.

The initial 25% density rises toward 50% as the middle fills. For the first seed:

| Step | Bit length | Overall ones | Middle-third ones |
|---|---:|---:|---:|
| 0 | 640,000 | 25.00% | 0.00% |
| 100,000 | 697,999 | 31.20% | 0.00% |
| 160,000 | 732,791 | 34.55% | 3.73% |
| 300,000 | 674,256 | 49.75% | 50.18% |
| 400,000 | 632,754 | 49.90% | 49.80% |

Thirds are recalculated from the current bit length; they are spatial snapshots,
not tracking the same original bit positions. The second seed has similar
sampled behavior, ending at 49.86% overall ones.

For comparison, the completed simple baseline in
`../structured-launch-10000-words/summary.csv` uses
`2^639999 + 2^159999 - 1`, also exactly 25% ones. It peaks at 733,592 odd bits
and first falls below its start at step 385,648. The inherited record suffixes
did not improve the peak over this simple baseline. They provide a more
structured startup and a second excursion after the first descent.

These examples support the feasibility of sparse-middle launch structures
and show subsequent mixing toward half ones. They do not establish that
25% maximizes peak or lifetime, or that such mixing forces every orbit to 1.

## Reproduce and inspect

Run from the repository root in PowerShell:

```powershell
$env:JAVA_HOME = 'C:\Users\Owner\.jdks\ms-21.0.12'
.\scripts\Analyze-CollatzLaunchProfiles.ps1
.\gradlew.bat test --tests '*StructuredLaunchExperimentTest' --tests '*CollatzIntegerTest'
.\gradlew.bat runStructuredCollatzLaunches
```

Defaults are the two record-based candidates, 10,000 words, 400,000 steps,
and `window` mode. Properties: `launchWords`, `launchSteps`, `launchOutput`,
`launchFamilies` (comma-separated), `launchMode` (`window`, `descent`, `resolve`).
All modes stop at 1; `descent` additionally stops at the first exact value below
the seed. `resolve` attempts to reach 1 within the given budget. Reusing an output
directory overwrites summaries and the selected families' artifacts; use a new
`launchOutput` to retain another run.

`summary.csv` records exact widths, shift totals, first descent, longest launch
run and its starting step, elapsed time, and a seed SHA-256 (over Java's positive
BigInteger byte representation). Each family has hexadecimal seed/final values,
a cancellation histogram, and samples for the first 512 steps and then every
10,000 steps. Samples include overall and spatial bit densities and trailing
ones. `first_peak_step` is the first state at the maximum observed bit length;
it need not be the largest numerical state within that bit length.

Four new tests validate trajectories against independent BigInteger arithmetic,
requested sparse weights and forced runs, the all-ones closed form across word
boundaries, and exact inheritance of both saved record prefixes. These and the
existing CollatzInteger tests passed using the project JDK 21.
