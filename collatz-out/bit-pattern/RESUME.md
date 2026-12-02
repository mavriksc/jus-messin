# Collatz bit-pattern work — resume notes

Last updated: 2026-08-19

## Objective

Use Kotlin to generate and stress-test exact bitwise Collatz hypotheses, with
special attention to:

- shift/self-add/+1 rather than treating `3n+1` as an unrelated number;
- repeated and sliding four-bit patterns;
- launch conditions that create long paths and high intermediate values;
- exact residue partitions and transitions that could support strong
  induction;
- a proof-oriented representation once the computational structure is clear.

Do not mistake bounded coverage, random-looking behavior, or measure-one
results for a proof of the Collatz conjecture. The unresolved target remains
the nonempty, nonperiodic boundary frontier.

## Core model

For an odd value, use the accelerated step

```text
A(n) = (3n + 1) / 2^v2(3n+1).
```

The raw operation is retained as

```text
3n + 1 = n + (n << 1) + 1.
```

The final `+1` clears the trailing run of ones emitted by the self-addition.
An exact cancellation word `(k1,...,km)` selects one odd source residue modulo
`2^(K+1)`, where `K=sum(ki)`, and has affine form

```text
(3^m n + C) / 2^K.
```

It is multiplicatively contracting exactly when `2^K > 3^m`.

## Main implementation

- `src/main/java/org/mavriksc/messin/collatz/BitPatternAnalysis.kt`
  contains residue classes, cancellation words, launch records, trailing-one
  blocks and family transitions, cycle audits, coverage trees, and Lean
  certificate generation.
- `src/main/java/org/mavriksc/messin/collatz/WideBinaryCollatz.kt`
  contains the arbitrary-width packed integer, million-bit experiment,
  contraction-delay analysis, repeated-pattern scans, high-bit boundary
  audits, and bit-lift induction coverage.
- `src/test/java/org/mavriksc/messin/collatz/BitPatternAnalysisTest.kt`
  currently has 48 passing tests.
- `formal/collatz/Collatz/` contains the Lean model and proofs.

## Arbitrary-width packed Collatz

`SimdBinaryCollatz` stores a mutable unsigned value in little-endian 64-bit
lanes. It accepts arbitrary-length binary strings and performs the exact
in-place operation `n + (n << 1) + 1`, followed by a packed right shift.

The layout is SIMD-friendly for lane-wise statistics. The update itself has a
cross-lane carry chain and is intentionally not described as fully vectorized.
Multi-lane trajectories are cross-checked against `BigInteger`.

### Million-bit run

A deterministic random one-million-bit odd value was run for one million
accelerated steps:

```text
initial width                 1,000,000 bits
final width                     586,234 bits
maximum width                 1,000,004 bits
mean cancellation              1.998729 bits
maximum cancellation                 19 bits
longest cancellation-1 run           19 steps
runtime                              ~9 seconds
```

The drift agrees with

```text
log2(3) - mean cancellation ≈ -0.41377 bits per odd step.
```

This validates the typical random-suffix model but does not control an
exceptional correlated trajectory.

## Exact noncontracting-prefix mass

Every local starting point in the million-step stream was followed until its
first prefix satisfying `2^K > 3^m`.

- Longest local delay: 160 steps.
- Maximum cancellation debt: 17.
- The longest word had 254 cancellations and crossed the exact contraction
  boundary on its final step.

For fixed `m` and `K`, there are `choose(K-1,m-1)` positive cancellation
words, each with dyadic mass `2^-K`. A dynamic count retaining only words that
remain noncontracting at every prefix gives an exact finite survival mass.
It closely matches the wide run:

| Prefix steps | Expected survivors per million | Observed |
| ---: | ---: | ---: |
| 10 | 64,514 | 64,358 |
| 40 | 2,986 | 3,024 |
| 80 | 140 | 146 |
| 159 | 0.74 | 1 |

This supports an almost-everywhere 2-adic statement only. A finite natural
counterexample could lie in the measure-zero remainder.

## Trailing-one blocks and family transitions

Write a source with exactly `r` trailing ones as

```text
n = 2^r q - 1,  q odd.
```

After the forced `r-1` single-cancellation steps, put

```text
s = v2(3^r q - 1).
```

The complete block destination is

```text
B(r,s,q) = (3^r q - 1) / 2^s.
```

The block contracts asymptotically exactly when

```text
2^(r+s) > 3^r.
```

Refining by the next trailing-one count `r'` gives one exact source-cofactor
class and affine transition

```text
q  = q0  + 2^(s+r'+1)t
q' = q0' + 2*3^r t.
```

Simple one-block rankings fail. In the width-16 census, `q`, `r`, and
cancellation debt can all rise on nondecreasing blocks.

### Repeated-state pressure

For a fixed family state, set

```text
A = 3^r
D = 2^(r+s)
C = 2^s - 1
F(q) = (A-D)q + C.
```

Repeated transitions satisfy

```text
D F(q') = A F(q).
```

Since `A` is odd and `D` is a power of two, a fixed noncontracting state can
repeat only finitely often. The bound is sharp for seed `65531`. This excludes
one fixed repeated family state, not an infinite nonperiodic state sequence.

### Bounded cycles

Every closed family word composes to `Dq'=Aq+C`. A fixed positive cofactor
requires `(D-A)q=C`, hence `A<D` and divisibility by `D-A`.

The observed width-16 family graph has 355,552 simple cycles through length
four. Only the trivial `1 -> 1` cycle has an exact positive integral fixed
candidate. This is a bounded graph audit, not a global cycle proof.

## Launch records

The exhaustive exact-width scan covers all 8,388,607 odd seeds through 24
bits.

Notable records:

```text
width 16:  85 odd steps, seed 35655
width 19: 109 odd steps, seed 381727
width 21: 141 odd steps, seed 1126015
width 23: 155 odd steps, seed 8088063
width 24: 181 odd steps, seed 13421671 = 0xCCCC67
```

`0xCCCC67` reaches a maximum odd pre-descent value of `530,568,751,445`.
Its source residue stabilizes after 16 extensions and then has 165 consecutive
zero lifts before contraction. Therefore residue stabilization is necessary
for a finite source but does not itself give a short escape bound.

## Repeated four-bit patterns

The structured grid covers every nonzero repeated nibble, all 128 odd byte
suffixes, and repeat counts one through six: 11,520 seeds.

Largest delays:

```text
0xCCCC67    181
0x444441B   117
0x999993F    91
0xEE2F       80
0xFFFFFF     71
```

The `C...C67` record is an isolated resonance, not a growing family:

```text
0xCCC67      22 steps
0xCCCC67    181 steps
0xCCCCC67    20 steps
```

Other leading repeated-pattern resonances have the same rise-and-collapse
shape. Low suffixes dominate average behavior, while a particular high-nibble
alignment can create a large finite excursion.

## Exact high-bit influence theorem

If two odd states differ by `2^d u`, with `u` odd, compare their raw
numerators:

```text
3(n + 2^d u) + 1 = (3n + 1) + 3*2^d u.
```

Lean proves:

- base cancellation `k<d`: both retain exact cancellation `k`;
- `k>d`: the perturbed source cancels exactly `d`;
- `k=d`: the perturbed numerator gains at least one additional factor of two.

Thus high bits cannot influence a trajectory before its cancellation-word
modulus reaches them, and the first cancellation that reaches the difference
bit must split the trajectories.

All 9,600 adjacent pairs in the repeated-pattern grid split at exactly that
first permissible boundary. Every post-prefix difference has the predicted
valuation `d-K`.

For `0xCCCC67 -> 0xCCCCC67`:

```text
first changed bit                   d = 26
shared odd steps                       18
shared cancellations               K = 25
remaining difference valuation     d-K = 1
next base/lift cancellations        1 / 5
delay change                        181 -> 20
```

## Bit-lift induction

If a lower-bit base has a descending exact word with total cancellation `K`,
adding source bits only at positions `B>=K+1` preserves the complete word and
its descent. Only cases whose certificate reaches bit `B` first need fresh
analysis.

Coverage of newly introduced odd numbers:

| Width | Inherited | Boundary cases | Inherited fraction |
| ---: | ---: | ---: | ---: |
| 10 | 203 | 52 | 79.30% |
| 16 | 14,774 | 1,609 | 90.17% |
| 20 | 245,402 | 16,741 | 93.61% |
| 24 | 3,995,411 | 198,892 | 95.26% |

There is one terminal lower base, `1`, at each width. Inherited certificates
plus this terminal case equal the adaptive residue tree's certified slots;
boundary cases equal its open slots exactly. Tests check the equivalence at
every represented depth.

## Latest boundary-repair result

At a bit-lift boundary, let the common prefix have `m` steps and `K`
cancellations, and let `d=B-K` be the remaining distance to the changed bit.
The current state difference is exactly `2^d 3^m`.

If the base cancellation is `k>d`, with base destination `a`, then the lift
cancels exactly `d` and has destination

```text
2^(k-d) a + 3^(m+1).
```

If `k=d`, then after the shared `d` shifts the lift has even quotient

```text
a + 3^(m+1),
```

which must be normalized further. These branch equations are checked across
the bounded audit and proved in Lean in `ExactWord.lean`.

At width 24:

```text
boundary cases                         198,892
resolve on split step                   65,484  (32.9%)
resolve within four repair steps       110,667  (55.6%)
mean repair depth                         7.382
maximum repair depth                       166  (0xCCCC67)
maximum post-split cancellation debt        14
```

The two exact boundary branches occur almost equally often:

| Branch | Count | Immediate | Within 4 | Mean repair | Maximum |
| --- | ---: | ---: | ---: | ---: | ---: |
| Base cancellation above boundary | 99,468 | 15% | 42% | 9.50 | 166 |
| Base cancellation at boundary | 99,424 | 51% | 69% | 5.26 | 135 |

The at-boundary branch is easier because its additional cancellation pays
down debt immediately.

Most recent finding: all 65,484 split prefixes that were multiplicatively
contracting also descended immediately. There were zero finite affine-
threshold exceptions through width 24. This is empirical and should be the
next theorem target; generic contracting words can have finite exceptions, so
the special bit-lift structure must be used if it is universally true.

## Formal results

Lean currently proves, among other supporting lemmas:

- shift/self-add identity and trailing-one resolution;
- exact cancellation-word affine composition;
- unique source suffix modulo `2^(K+1)`;
- periodic lifting of exact words and inherited descent;
- high-bit prefix invariance;
- all three first-boundary perturbation cases;
- explicit post-boundary destination formulas;
- trailing-one block descent criteria and unique terminal factorization;
- exact family transition and periodic lift;
- repeated-state pressure identities;
- affine cycle fixed-point and divisibility criteria;
- finite-source canonical-residue stabilization.

The finite generated coverage artifact reconstructs every exact step in Lean
and deliberately proves incompleteness while open leaves remain.

## Ideas that failed or remain insufficient

- Average cancellation near two proves typical shrinkage, not all paths.
- An infinite deterministic trajectory need not repeat because the state
  space is unbounded.
- Eventual zero residue lifts are necessary for a finite natural, but can
  persist for at least 165 steps before contraction.
- `q`, trailing-one count, bit length, Hamming weight, and cancellation debt
  are not universal one-block ranking functions.
- A repeated coarse family state cannot persist forever, but an infinite
  nonperiodic changing-state sequence is still unresolved.
- `0xCCCC67` is not a monotone repeated-`C` family; it is a finite boundary
  resonance.
- Increasing finite residue-tree depth alone cannot remove the all-ones
  2-adic branch.

## Most promising next work

1. Prove or refute the bounded observation that a contracting first-boundary
   prefix always descends for a bit lift. Use the explicit branch formulas and
   the affine descent threshold; do not assume generic contracting words have
   no exceptions.
2. For noncontracting split prefixes, use the exact normalized repair state
   rather than only the cancellation pair. Group by remaining debt and the
   low residue of `a + 3^(m+1)`.
3. Determine whether one or a bounded number of boundary repairs always
   enters an inherited cylinder. The current repair-depth tail reaches 166,
   so any proposed bound must explain the known resonances.
4. Connect the branch equations to the `(r,s,r')` family-transition graph and
   look for a pressure quantity that survives changing states.
5. Keep the proof boundary explicit: finite audits guide theorem selection but
   do not establish global termination.

## Generated artifacts to inspect first

- `collatz-out/bit-pattern/PROOF-DIRECTIONS.md`
- `collatz-out/bit-pattern/bit-lift-induction-coverage.csv`
- `collatz-out/bit-pattern/bit-lift-boundary-repair-classes.csv`
- `collatz-out/bit-pattern/launch-width-records.csv`
- `collatz-out/bit-pattern/launch-repeated-pattern-boundary-splits.csv`
- `collatz-out/bit-pattern/launch-repeated-pattern-resonances.csv`
- `collatz-out/bit-pattern/million-bit-packed-launch-tail.csv`
- `collatz-out/bit-pattern/trailing-one-family-cycle-depth-summary.csv`
- `collatz-out/bit-pattern/GeneratedCoverage.lean`

## Verification status

Verified at the end of this session:

```text
Kotlin/JUnit                         48 tests passing
Lean library build                  8,715 jobs passing
GeneratedCoverage.lean              passes standalone Lean check
Repeated-pattern boundary grid      9,600/9,600 exact split checks
Bit-lift/residue frontier equality  tested through represented depths
```

Useful commands:

```powershell
.\gradlew.bat runCollatzBitPatterns
.\gradlew.bat runWideCollatz
.\gradlew.bat runCollatzLaunchWidthScan

cd formal\collatz
lake build
lake env lean ..\..\collatz-out\bit-pattern\GeneratedCoverage.lean
```
## the next output after stopping. 
The zero split exceptions point to a broader and potentially much stronger conjecture: for an exact nonterminal Collatz word, the first prefix with 2^K > 3^m may already be the first prefix below its source. Generic affine maps allow finite exceptions, but exact cancellation residues may exclude every valid exception except the fixed source 1.
Before attempting that proof, I’m auditing every trajectory through 24 bits for a prefix that is multiplicatively contracting yet still not below its starting value. This tests the actual stronger statement, not just the bit-lift subset.

The project JDK is Java 21 at `C:\Users\Owner\.jdks\ms-21.0.12`.

