# Proof directions from the bit-pattern search

This note separates proved identities from finite observations. It is not a
proof of the Collatz conjecture.

## 1. What the finite suffix tree says

At width 16 the adaptive tree has 7,309 nodes. Its certified leaves cover
29,864 of the 32,768 odd suffixes; 2,904 suffixes (8.862305%) remain open.
The unresolved density falls with depth in the current search:

| width | open odd suffixes | total odd suffixes | open density |
|---:|---:|---:|---:|
| 8 | 33 | 128 | 25.781250% |
| 12 | 282 | 2,048 | 13.769531% |
| 16 | 2,904 | 32,768 | 8.862305% |
| 22 | 105,670 | 2,097,152 | 5.038738% |

The count grows while the density falls, so density decay alone cannot prove
that every natural input is eventually certified.

No finite tree made only of contracting cancellation-word leaves can be
complete. The nested suffix branch

```text
1, 11, 111, 1111, ...
```

forces cancellation prefixes `[1]`, `[1,1]`, `[1,1,1]`, ... . Such a prefix
has multiplier `3^m / 2^m > 1`, so it never contracts. Its compatible 2-adic
limit is `-1`. Lean proves both that repeated-one words do not contract and
that every fixed natural number eventually leaves these nested all-ones
classes. This means the replacement needs an infinite but productive tree, or
a parametric family rule—not a larger finite depth alone.

## 2. The dominant open-frontier pattern

For a width-16 open suffix, the number `r` of trailing source ones exactly
matches one plus the initial run of cancellation-one steps. The open fraction
rises sharply with `r`:

| trailing ones `r` | open / possible width-16 suffixes |
|---:|---:|
| 2 | 565 / 8,192 |
| 4 | 563 / 2,048 |
| 6 | 322 / 512 |
| 8 | 117 / 128 |
| 10 | 32 / 32 |
| 16 | 1 / 1 |

This is why enumerating individual suffixes becomes inefficient precisely near
long trailing-one clumps.

## 3. Parametric replacement for those leaves

Write an odd source with exactly `r` trailing ones as

```text
n = 2^r q - 1,   q odd.
```

After `r - 1` forced accelerated steps with cancellation one, let

```text
s = v2(3^r q - 1).
```

The terminating step has cancellation `s + 1`, and the exact complete-block
destination is

```text
B(r,s,q) = (3^r q - 1) / 2^s.
```

For fixed `(r,s)`, exact valuation selects one odd residue class of `q` modulo
`2^(s+1)`. The block descends below its original source exactly when

```text
(2^(r+s) - 3^r) q > 2^s - 1.
```

Thus:

- if `2^(r+s) <= 3^r`, no sufficiently large member contracts;
- if `2^(r+s) > 3^r`, only an explicitly bounded finite set of small `q`
  values can fail to descend;
- the minimum contracting `s` begins `1,2,2,3,3,4,5,5,6,6,7,8,...` for
  `r = 1,2,...`.

Kotlin generates these classes in `trailing-one-block-classes.csv` and tests
their exact trajectories. Lean's `Collatz.TrailingOneBlock` proves the sharp
descent equivalence above.

### Exact next-family transition

If the destination has `r'` trailing ones, fixing `(r,s,r')` selects one
source-cofactor class

```text
q = q0 + 2^(s+r'+1)t.
```

The next odd cofactor is then exactly

```text
q' = q0' + 2*3^r*t.
```

Lean proves this periodic transition identity and proves that multiplication
by `3^r` selects at most one residue modulo any power of two. This exposes the
next difficulty: a purely dyadic input partition maps to an arithmetic
progression carrying an odd `3^r` factor.

Lean also proves that every positive odd `q` has some finite positive `s` and
odd destination satisfying `3^r q - 1 = 2^s destination`. Thus there is no
missing infinite-valuation branch for positive natural inputs.

The complete width-16 census contains 32,767 first-block transitions. Of
these, 23,386 descend immediately and 9,381 do not. The nondecreasing cases
rule out several simple ranking candidates:

- `q' > q` in 8,016 cases;
- `r' >= r` in 2,818 cases;
- cancellation debt is unchanged in 1,590 cases and increases in 554 cases.

So neither `(r,q)` lexicographic order nor cancellation debt is a universal
one-block ranking.

### Repeated-state escape

An apparent self-loop in the coarse `(r,s)` graph cannot persist forever for
a fixed positive natural cofactor. Set

```text
A = 3^r
D = 2^(r+s)
C = 2^s - 1
F(q) = (A-D)q + C.
```

While the same state repeats, `D q' = A q + C` and therefore

```text
D F(q') = A F(q).
```

For a noncontracting state `A>D`; `F(q)` is a positive integer. Since `A` is
odd and `D` is a power of two, every additional repeat consumes `r+s` factors
of two from the initial `F(q)`. Hence the number of additional consecutive
repeats is at most

```text
floor(v2(F(q)) / (r+s)).
```

Kotlin checks this bound along every width-16 block path. Seed `65531` is
sharp: `(r,s)=(2,1)`, `q=16383`, `F(q)=16384`, and it takes five blocks in
that state (four additional repeats) before escaping. Lean proves the pressure
scaling identity, its `k`-fold iteration
`D^k F(q_k)=A^k F(q_0)`, and that a noncontracting family cannot have a
positive fixed cofactor. Because any fixed multi-state cycle word composes to
one affine `(A,C,D)` map, the iterated identity applies to fixed cycle words as
well as one-state loops.

This removes infinite repetition of any one fixed family state. It does not
yet exclude an infinite nonperiodic sequence of changing states.

### Bounded family-cycle audit

A closed family-state word composes to

```text
Dq' = Aq + C.
```

It can be a fixed cycle only if `(D-A)q=C`; an integer candidate exists only
if `D-A` divides `C`, and a positive candidate with `C>0` requires `A<D`.
Lean proves all three statements. Kotlin then reconstructs the sole candidate
and replays every required valuation rather than accepting the coarse graph
cycle by itself.

Among simple cycles in the observed width-16 family graph, the audit found:

- through length 3: 13,779 cycle words, of which 10,715 have a contracting
  but nonintegral fixed point, 3,063 are noncontracting, and one is the
  trivial `1 -> 1` cycle;
- through length 4: 355,552 cycle words, with 294,644 contracting nonintegral,
  60,907 noncontracting, and again only the trivial exact cycle.

No nontrivial exact cycle was found. This is a finite audit of states observed
through 16-bit launches, not exclusion of larger or unobserved cycles.

### One-million-bit packed experiment

A deterministic random odd value with exactly 1,000,000 bits was run for
1,000,000 accelerated odd steps using packed 64-bit lanes. It ended at
586,234 bits; the path maximum was 1,000,004 bits and it first fell below its
starting width at step 22. The mean cancellation was `1.998729` bits, the
largest cancellation was 19, and the longest consecutive run of one-bit
cancellations was 19.

The observed drift is almost entirely the expected multiplicative balance:

```text
log2(3) - 1.998729 ≈ -0.41377 bits per accelerated odd step.
```

Cancellation counts closely follow the geometric `1/2^k` distribution and
sampled Hamming weights stay near one half of the active width. This supports
the random-suffix model for a typical very wide finite input. It is not an
induction argument: a hypothetical exceptional trajectory may correlate its
future suffixes and systematically avoid the average cancellation rate.

Every local starting point in the million-step stream was also followed until
its first prefix with `2^K > 3^m`. The longest launch remained noncontracting
for 159 odd steps and crossed the boundary at step 160 with `K=254`; its
maximum cancellation debt was 15. Across the 32 longest launches, the exact
nested source residues had zero-valued lift chunks, but no zero-lift run was
longer than six steps. The 160-step record had 60 zero lifts, a longest run of
five, and a nonzero final lift.

There is an exact finite count behind this behavior. For `m` steps and total
cancellation `K`, there are `choose(K-1,m-1)` positive cancellation words,
and each word is one odd source residue of dyadic mass `2^-K`. A dynamic count
that retains only words satisfying `2^K <= 3^m` at every prefix gives the
exact survival mass. It closely predicts the wide trajectory:

| Prefix steps | Exact surviving mass | Expected per 1,000,000 | Observed |
| ---: | ---: | ---: | ---: |
| 10 | 0.0645142 | 64,514 | 64,358 |
| 40 | 0.00298613 | 2,986 | 3,024 |
| 80 | 0.000139556 | 140 | 146 |
| 120 | 0.00000930614 | 9.31 | 14 |
| 159 | 0.000000743446 | 0.74 | 1 |

This supports an almost-everywhere statement over odd 2-adic suffixes, not a
universal statement over naturals. Lean now proves the complementary finite
source fact: once a power-of-two modulus exceeds a natural source, its
canonical congruent residue equals the source and therefore must stabilize;
an extension preserves that residue exactly when its new high-bit lift chunk
is zero. A hypothetical infinite natural trajectory must consequently produce
an indefinitely noncontracting cancellation word whose residue lifts are
eventually all zero. Ruling out that conjunction is a sharper remaining proof
target than ruling out arbitrary random nonperiodic words.

## 4. Launch conditions found through 16 bits

The strongest peak launch in the exhaustive odd scan is seed `60975`
(`1110111000101111₂`): it reaches raw peak `593,279,152`, takes 334 raw steps
to 1, and needs 80 accelerated odd steps before first reaching a lower odd
value. Its maximum cancellation debt is 12.

The longest path is seed `52527` (`1100110100101111₂`): 339 raw steps to 1.
It reaches a lower odd value after 11 accelerated odd steps.

At complete-block granularity, seed `35655` is the longest launch through 16
bits: 32 trailing-one blocks, comprising 85 accelerated odd steps, before it
reaches lower odd value `29405`. Seed `60975` takes 27 blocks and 80 odd steps.

These are useful stress cases for candidate ranking functions. They are finite
observations, not universal launch classifications.

### Wider launch and repeated-nibble census

The exact-width scan now covers all 8,388,607 odd seeds from 2 through 24
bits. The upper launch-delay records continue to grow irregularly: 85 odd
steps at width 16, 109 at width 19, 141 at width 21, 155 at width 23, and 181
at width 24. The width-24 record is

```text
13,421,671 = 0xCCCC67 = 1100 1100 1100 1100 0110 0111₂.
```

It has cancellation word length 181, total cancellation 287, maximum debt
16, lower attachment value 12,335,167, and maximum odd pre-descent value
530,568,751,445. Its exact source residue becomes the finite seed after 16
extensions and then has 165 consecutive zero lift chunks before contraction.
Thus eventual residue stabilization is necessary for a finite source but does
not itself provide a short escape bound.

The repeated `C` pattern is a finite resonance rather than a parametric launch
family. In the family `0xC...C67`, four repeats give the 181-step record, five
repeats fall to 20 steps, and six or more repeats stabilize at 19 steps over
the tested range. This behavior follows the exact periodic-word theorem:
adding a higher nibble preserves a cancellation prefix only until that word's
required source modulus reaches the newly changed bits. The trajectories can
then split sharply.

A broader grid evaluated every nonzero repeated nibble, all 128 odd byte
suffixes, and repeat counts one through six (11,520 structured seeds). The
largest delays were:

| Seed | Repeated nibble | Suffix | Odd steps to lower |
| --- | ---: | ---: | ---: |
| `0xCCCC67` | `C` | `67` | 181 |
| `0x444441B` | `4` | `1B` | 117 |
| `0x999993F` | `9` | `3F` | 91 |
| `0xEE2F` | `E` | `2F` | 80 |
| `0xFFFFFF` | `F` | `FF` | 71 |

Low suffixes are highly predictive, especially suffixes with long trailing
one runs, but the repeated high nibble can create isolated carry-boundary
resonances. The exact suffix class, rather than Hamming weight or clump count
alone, remains the appropriate unit for induction.

Aggregating all 11,520 grid records by the suffix's trailing-one count makes
the hierarchy clear:

| Initial trailing ones | Records | Mean odd steps to lower | Maximum |
| ---: | ---: | ---: | ---: |
| 1 | 5,760 | 1.00 | 1 |
| 2 | 2,880 | 3.83 | 117 |
| 3 | 1,440 | 5.73 | 181 |
| 4 | 720 | 8.20 | 80 |
| 5 | 360 | 10.40 | 53 |
| 6 | 180 | 13.86 | 91 |
| 7 | 90 | 17.70 | 54 |
| 8 | 90 | 18.37 | 71 |

The first row is exact, not empirical coincidence: one trailing source bit
means `n ≡ 1 (mod 4)`, so the first accelerated step cancels at least two bits
and falls below every `n>1`. Larger clumps force their known run of one-bit
cancellations, but their worst delays are not monotone because the terminating
carry state and higher suffix bits control the subsequent family transition.

### Exact high-bit influence boundary

Let two odd sources differ by `2^d u` with `u` odd. Comparing their raw
numerators gives

```text
3(n + 2^d u) + 1 = (3n + 1) + 3*2^d u.
```

Lean proves the resulting three-way cancellation rule:

- if the base cancellation is `k < d`, both cancellations remain exactly
  `k`;
- if `k > d`, the perturbed source cancels exactly `d`;
- if `k = d`, the perturbed numerator is divisible by `2^(d+1)` and therefore
  cannot retain exact cancellation `d`.

Consequently, high bits cannot affect a trajectory before the accumulated
word modulus reaches them, and the first cancellation that reaches the
current difference bit must split the two cancellation sequences. The
`RealizesWord.add_highBits` theorem separately proves the complete shared
prefix and its affine destination lift.

All 9,600 adjacent pairs in the repeated-nibble/suffix grid split at exactly
this first permissible boundary. None split early, none share an extra
cancellation after the boundary, and every difference valuation after the
common prefix equals `d-K` as predicted.

For `0xCCCC67 -> 0xCCCCC67`, the added hexadecimal `C` begins at bit 24 but
has two low zero bits, so the first changed bit is `d=26`. The paths share
exactly 18 steps with total cancellation `K=25`. Their difference then has
valuation one. At the next step the base cancels one bit while the lift
cancels five, and their launch delays split from 181 to 20.

The strongest local repeated-pattern resonances have the characteristic
rise-and-collapse shape:

| Center seed | Previous delay | Center | Next delay | Prominence |
| --- | ---: | ---: | ---: | ---: |
| `0xCCCC67` | 22 | 181 | 20 | 159 |
| `0x444441B` | 40 | 117 | 34 | 77 |
| `0xEE2F` | 23 | 80 | 15 | 57 |
| `0x999993F` | 38 | 91 | 32 | 53 |

### Bit-lift induction coverage

The same theorem gives a direct induction rule. Suppose a lower-bit base has
a descending exact word with total cancellation `K`. Every lift obtained by
adding bits only at positions `B >= K+1` follows that word and also descends.
Only bases whose certificate reaches bit `B` first require a new boundary
case.

Exhaustive counts for the new odd values at each width are:

| Lifted width | Inherited certificates | Boundary cases | Inherited fraction |
| ---: | ---: | ---: | ---: |
| 10 | 203 | 52 | 79.30% |
| 16 | 14,774 | 1,609 | 90.17% |
| 20 | 245,402 | 16,741 | 93.61% |
| 24 | 3,995,411 | 198,892 | 95.26% |

There is also one terminal lower base, `1`, at every width. Treating that
known terminal case as certified makes this partition exactly equal to the
existing adaptive residue tree: at base width 16, for example, the tree has
29,864 certified slots and 2,904 open slots, while the width-17 lift audit has
29,863 inherited certificates, terminal base `1`, and the same 2,904 boundary
cases. Kotlin checks this equality at every tested depth.

This unifies the bitwise-induction and residue-tree views. It gives a sound
rule covering an increasing fraction of each new width, but the nonempty
boundary frontier remains the same mathematical obstruction rather than a
new proof of completeness.

## 5. Most promising next proof obligations

1. Connect Lean's proved unique dyadic residue theorem to the explicit
   generated inverse/residue formula for `s = v2(3^r q - 1)`.
2. Connect the finite-valuation existence theorem to uniqueness of the odd
   factorization, then replace high-trailing-one subtrees by one total
   `(r,s,q)` family node.
3. Send contracting branches to the existing strong-induction descent theorem;
   enumerate their finite threshold exceptions exactly.
4. Use the proved `(r,s,r')` periodic transition to refine noncontracting
   branches through multiple blocks. Fixed periodic words now have an iterated
   pressure invariant; the remaining target is a well-founded argument for an
   infinite nonperiodic sequence of changing words over the mixed 2/3
   congruences.
5. Validate any proposed measure against the launch records, especially 60975,
   35655, and the other high-debt paths before formalizing it.

The unresolved mathematical core is step 4. The current work makes its cases
more structured, but does not yet supply the required well-founded decrease.
