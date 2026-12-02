# Collatz bit-pattern analysis

The proof-oriented unit is the accelerated odd step

```text
A(n) = (3n + 1) / 2^v2(3n + 1)
```

where `v2(x)` is the number of trailing zero bits in `x`.

## Exact facts represented by the output

- An even Collatz step is a right shift. Destination window `i` is therefore source window `i + 1`.
- For odd `n > 1`, the accelerated step decreases exactly when `v2(3n + 1) >= 2`.
- `v2(3n + 1) = 1` exactly when `n mod 4 = 3`.
- `v2(3n + 1)` is exactly the number of trailing one bits in `3n`: the final `+1` clears that clump and sets the next zero.
- Exactly `k` flipped trailing ones occurs for one odd suffix modulo `2^(k+1)`: `(2^k - 1)/3` when `k` is even and `(5*2^k - 1)/3` when `k` is odd. Its exact frequency among odd inputs is `1/2^k`.
- A trailing clump of `r` one bits produces exactly `r - 1` consecutive accelerated steps with `v2 = 1`.

The final fact gives a precise version of the clump-cancellation idea. If

```text
n = 2^r q - 1
```

with `q` odd, then `n` ends in exactly `r` one bits. After `r - 1` single-shift accelerated steps, the trajectory reaches

```text
2 * 3^(r - 1) * q - 1
```

which is `1 mod 4`; its next accelerated step therefore absorbs at least two
shifts and decreases relative to that run-end value. It need not yet be below
the original source.

A more useful parametric block keeps the terminating valuation. Put

```text
s = v2(3^r q - 1).
```

Then the `r - 1` forced single-shift steps plus the terminating step have
cancellation word `[1, ..., 1, s + 1]`, and their exact destination is

```text
B(r,s,q) = (3^r q - 1) / 2^s.
```

Compared with the source `2^r q - 1`, this block is asymptotically contracting
exactly when `2^(r+s) > 3^r`. For a contracting `(r,s)` pair, the remaining
finite exceptions are given explicitly by
`(2^(r+s) - 3^r)q <= 2^s - 1`.

## Files

- `pattern-states.csv`: descriptive features of each 4-bit pattern.
- `seeds.csv`: repeated and sliding nibble seed families.
- `transitions.csv`: position-aware transitions for active 4-bit windows only.
- `odd-residue-classes.csv`: exact low-nibble partition by guaranteed trailing-zero count.
- `accelerated-odd-steps.csv`: empirical odd-step observations, including bit length, Hamming-weight change, and predicted single-shift run length.
- `odd-bit-decomposition.csv`: aligned binary values for `n`, `n << 1`, `3n`, and `3n + 1`, retaining the raw mechanism hidden by acceleration.
- `self-add-carries.csv`: the bit-by-bit carry trace for `n + (n << 1)`.
- `self-add-state-machine.csv`: the complete eight-transition finite-state machine for that self-addition, suitable for bitwise induction.
- `self-add-trailing-one-classes.csv`: the unique source suffix and carry-state path that makes `3n` emit exactly `k` trailing ones, for each `k` through the configured bit width.
- `emission-class-transitions.csv`: the exact suffix of the unconsumed higher-bit quotient `q` that selects the next cancellation length after `n = r_k + 2^(k+1)q` maps to `6q + 1` or `6q + 5`.
- `cancellation-word-classes.csv`: exact source suffixes for observed finite cancellation words `(k1,...,km)`. A word with total `K` shifts occupies one odd residue modulo `2^(K+1)` and therefore has exact frequency `1/2^K` among odd inputs.
  It also records the exact block form `(3^m*n + C)/2^K`, whether `2^K > 3^m`, and the minimum source above which that entire word decreases.
- `contracting-word-exception-audit.csv`: checks finite arithmetic members below a contracting word's descent threshold, distinguishing valid non-descent from paths that hit `1` early or fail to realize the full proposed word.
- `noncontracting-cancellation-frontier.csv`: every cancellation prefix through twelve odd steps that still satisfies `2^K <= 3^m`, plus the minimum next cancellation that moves it into the contracting region.
- `launch-records.csv`: every odd launch seed through the configured maximum, its total path and peak excursion, and a stepwise certificate ending at its first lower odd value for strong-induction attachment.
- `launch-condition-summary.csv`: launch records grouped by their exact cancellation word to the first lower odd value, with the longest-path and highest-excursion examples for each source suffix.
- `launch-prefix-summary.csv`: launch conditions grouped by their first eight cancellation lengths, ranking intrinsic pre-descent delay and excursion separately from an inherited lower tail.
- `launch-certificate-steps.csv`: raw shift/self-add/+1 steps for intrinsic launches, ending exactly when each seed reaches a lower odd value that can attach to an inducted path.
- `residue-coverage-tree.csv`: an adaptive binary partition of odd suffixes. `CERTIFIED` leaves inherit a complete exact contracting descent certificate, `SPLIT` nodes refine by one higher bit, and `OPEN` leaves are the explicit bounded-search frontier.
- `residue-coverage-summary.csv`: exact dyadic counts of certified and open odd suffix slots at the configured coverage width; open slots are never counted as proved.
- `residue-coverage-tree.dot`: the same partition as a Graphviz directed tree (green certified leaves, blue split nodes, red open leaves).
- `GeneratedCoverage.lean`: standalone Lean source containing the generated tree, reconstructed `RealizesWord` proofs for every certified trajectory, leaf-soundness proofs, and either a checked completeness theorem or a checked incompleteness theorem. Root coverage, accelerated odd termination, and ordinary raw Collatz termination for every positive natural are emitted only for a tree with no open leaves.
- `trailing-one-clump-resolution.csv`: each distinct observed odd value followed through its forced expanding run and the first guaranteed descending odd step. The actual and required terminating zero counts show exactly when the complete block falls below its starting value.
- `trailing-one-block-classes.csv`: the exact two-parameter `(r,s)` partition of odd cofactors `q`, its block formula, sharp contraction boundary, and finite descent threshold.
- `trailing-one-family-transition-classes.csv`: exact `(r,s,r')` refinements. Each row gives the unique dyadic source-cofactor class and the affine next-cofactor progression.
- `trailing-one-family-transition-observations.csv`: the first complete trailing-one-family transition for every odd source in the configured launch range.
- `trailing-one-family-transition-summary.csv`: observed transition counts and decrease behavior grouped by `(r,s,r')`.
- `trailing-one-block-launch-paths.csv`: each launch grouped into complete trailing-one blocks, including parameter-state sequences, debt, peaks, and the repeated-state 2-adic escape-bound slack.
- `trailing-one-block-launch-summary.csv`: distribution and cumulative coverage by the number of complete blocks needed to reach a lower odd value.
- `trailing-one-family-cycle-audit.csv`: bounded simple cycles in the observed `(r,s)` transition graph, with the composed affine map, candidate fixed cofactor, and exact replay status.
- `trailing-one-family-cycle-summary.csv`: bounded cycle candidates grouped by arithmetic status.
- `trailing-one-family-cycle-depth-summary.csv`: the same status counts as the maximum cycle length increases; the detailed audit is intentionally capped below the larger sweep.
- `million-bit-packed-summary.csv`: aggregate cancellation and bit-length measurements for a deterministic one-million-bit packed value.
- `million-bit-packed-samples.csv`: periodic state fingerprints, bit lengths, and Hamming weights from that wide run.
- `million-bit-packed-launch-delay.csv`: distribution of the first exact multiplicatively contracting cancellation prefix from every local starting step.
- `million-bit-packed-launch-exceptions.csv`: the longest near-critical words, their cancellation debt, exact source suffix, and zero-residue-lift runs.
- `million-bit-packed-launch-tail.csv`: observed noncontracting-prefix survival against the exact dyadic mass obtained by counting all admissible cancellation words.
- `launch-width-records.csv`: exhaustive exact-bit-width launch records through the configured width, including delay, debt, and odd peak.
- `launch-repeated-nibble-family.csv`: a parameterized repeated-nibble/suffix family evaluated with arbitrary-precision integers.
- `launch-repeated-nibble-suffix-grid.csv`: launch ranking for every nonzero repeated nibble, every odd two-digit hexadecimal suffix, and each configured repeat count.
- `launch-repeated-nibble-grid-summary.csv` and `launch-repeated-suffix-grid-summary.csv`: maxima grouped separately by repeated nibble and low suffix.
- `launch-repeated-pattern-boundary-splits.csv`: adjacent repeated-pattern pairs checked at the exact bit where their shared cancellation prefix must split.
- `launch-repeated-pattern-resonances.csv`: isolated local delay maxima as one repeated nibble is added and then added again.
- `bit-lift-induction-coverage.csv`: new odd values at each width partitioned into certificates inherited from the lower-bit truncation and cases that reach the new bit boundary first.
- `residue-coverage-depth-sweep.csv`: certified/open dyadic mass as suffix depth increases.
- `residue-coverage-frontier-families.csv`: the open frontier grouped by trailing-source-one family, including certificate-width gaps.

Regenerate the CSV files with:

```powershell
.\gradlew.bat runCollatzBitPatterns
```

Run the packed arbitrary-width experiment with:

```powershell
.\gradlew.bat runWideCollatz
```

Run the bounded launch-width and repeated-nibble scans with:

```powershell
.\gradlew.bat runCollatzLaunchWidthScan
```

The packed type stores little-endian 64-bit lanes and performs the exact odd
update as `n + (n << 1) + 1` before shifting away the emitted zero suffix.
The storage is suitable for SIMD bit-statistic kernels, but the arithmetic
update retains a scalar cross-lane carry chain.

## Formal-proof boundary

Kotlin is being used to generate cases, test conjectured identities, and export certificate data. Before translating these results into a claimed proof, pause implementation and choose a proof-oriented language or tool based on support for bitvectors, modular arithmetic, induction over residue classes, graph/certificate visualization, and independently checked proofs.

The coverage graph is deliberately honest about its boundary. A finite graph
with any `OPEN` leaf is an exploration result, not a proof of global coverage.
Moreover, the all-ones suffix branch `1`, `11`, `111`, ... converges to the
2-adic value `-1`. It forces cancellation prefixes `[1]`, `[1,1]`, ... whose
multipliers are `3^m / 2^m`, so that branch cannot become a finite contracting
leaf. It is colored purple in the graph. Increasing finite depth alone can
therefore never produce a complete tree of only contracting suffix leaves.

The matching Lean model still provides the sound conditional endpoint, but a
usable global proof would need a parametric or infinite-refinement rule that
is well-founded for natural inputs, not merely a deeper finite tree.

After generation, check the Lean artifact from `formal/collatz` with:

```powershell
lake env lean ..\..\collatz-out\bit-pattern\GeneratedCoverage.lean
```

The generated file uses numeric source, destination, and cancellation data to
rebuild every `ExactStep`; it does not import CSV rows as axioms. With the
current finite-leaf model it should emit checked incompleteness because the
purple all-ones branch persists at every depth.
