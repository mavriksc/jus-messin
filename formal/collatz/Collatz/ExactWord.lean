import Collatz.BitArithmetic
import Collatz.CancellationWord

namespace Collatz

/-!
An exact word records more than aggregate divisibility: every accelerated
step must remove exactly the requested number of factors of two and produce
the next odd state.
-/

/-- One exact accelerated odd Collatz step. -/
structure ExactStep (source cancellation destination : ℕ) : Prop where
  sourceOdd : Odd source
  equation : 3 * source + 1 = 2 ^ cancellation * destination
  destinationOdd : Odd destination

/-- One exact step repeats every `2^(k+1)` source values. Its destination
increases by six for each source period. -/
theorem ExactStep.add_period
    {source cancellation destination : ℕ}
    (h : ExactStep source cancellation destination) (t : ℕ) :
    ExactStep
      (source + 2 ^ (cancellation + 1) * t)
      cancellation
      (destination + 6 * t) := by
  have hsourceEven : Even (2 ^ (cancellation + 1) * t) := by
    refine ⟨2 ^ cancellation * t, ?_⟩
    rw [pow_succ]
    ring
  have hdestinationEven : Even (6 * t) := by
    refine ⟨3 * t, by ring⟩
  refine ⟨h.sourceOdd.add_even hsourceEven, ?_,
    h.destinationOdd.add_even hdestinationEven⟩
  calc
    3 * (source + 2 ^ (cancellation + 1) * t) + 1 =
        (3 * source + 1) + 3 * 2 ^ (cancellation + 1) * t := by ring
    _ = 2 ^ cancellation * destination +
          3 * 2 ^ (cancellation + 1) * t := by rw [h.equation]
    _ = 2 ^ cancellation * (destination + 6 * t) := by
      rw [pow_succ]
      ring

/-- At the first changed bit, if the base cancellation lies strictly above
that bit, the perturbed step has an explicit exact destination. This is the
closed-form repair branch used by the bit-lift audit. -/
theorem ExactStep.lowerBitPerturbation
    {source destination d gap high : ℕ}
    (h : ExactStep source (d + gap + 1) destination)
    (hsourceLiftEven : Even (2 ^ d * high))
    (hhigh : Odd high) :
    ExactStep
      (source + 2 ^ d * high)
      d
      (2 ^ (gap + 1) * destination + 3 * high) := by
  have hfirstEven : Even (2 ^ (gap + 1) * destination) := by
    refine ⟨2 ^ gap * destination, ?_⟩
    rw [pow_succ]
    ring
  have hthreeOdd : Odd (3 * high) := (by norm_num : Odd (3 : ℕ)).mul hhigh
  refine ⟨h.sourceOdd.add_even hsourceLiftEven, ?_, hfirstEven.add_odd hthreeOdd⟩
  calc
    3 * (source + 2 ^ d * high) + 1 =
        (3 * source + 1) + 3 * 2 ^ d * high := by ring
    _ = 2 ^ (d + gap + 1) * destination + 3 * 2 ^ d * high := by
      rw [h.equation]
    _ = 2 ^ d * (2 ^ (gap + 1) * destination + 3 * high) := by
      rw [show d + gap + 1 = d + (gap + 1) by omega, pow_add]
      ring

/-- If the base cancellation lands on the changed bit itself, the quotient
after those shared shifts is `destination + 3*high`, which is even and must
be normalized further. -/
theorem ExactStep.boundaryBitPerturbation
    {source destination d high : ℕ}
    (h : ExactStep source d destination)
    (hhigh : Odd high) :
    3 * (source + 2 ^ d * high) + 1 =
        2 ^ d * (destination + 3 * high) ∧
      Even (destination + 3 * high) := by
  constructor
  · calc
      3 * (source + 2 ^ d * high) + 1 =
          (3 * source + 1) + 3 * 2 ^ d * high := by ring
      _ = 2 ^ d * destination + 3 * 2 ^ d * high := by rw [h.equation]
      _ = 2 ^ d * (destination + 3 * high) := by ring
  · exact h.destinationOdd.add_odd ((by norm_num : Odd (3 : ℕ)).mul hhigh)

/-- A trajectory realizes all cancellation lengths in order. -/
def RealizesWord : List ℕ → ℕ → ℕ → Prop
  | [], source, destination => source = destination ∧ Odd destination
  | cancellation :: rest, source, destination =>
      ∃ middle,
        ExactStep source cancellation middle ∧
          RealizesWord rest middle destination

theorem realizesWord_destination_odd
    {word : List ℕ} {source destination : ℕ}
    (h : RealizesWord word source destination) : Odd destination := by
  induction word generalizing source with
  | nil => exact h.2
  | cons cancellation rest ih =>
      rcases h with ⟨middle, _, hrest⟩
      exact ih hrest

/-- An exact natural-number trajectory satisfies the word's affine identity. -/
theorem realizesWord_affine
    {word : List ℕ} {source destination : ℕ}
    (h : RealizesWord word source destination) :
    let data := wordData word
    3 ^ data.stepCount * source + data.constant =
      2 ^ data.totalShifts * destination := by
  induction word generalizing source with
  | nil =>
      rcases h with ⟨rfl, _⟩
      simp [wordData]
  | cons cancellation rest ih =>
      rcases h with ⟨middle, step, hrest⟩
      have htail := ih hrest
      simp only [wordData]
      calc
        3 ^ ((wordData rest).stepCount + 1) * source +
              (3 ^ (wordData rest).stepCount +
                2 ^ cancellation * (wordData rest).constant) =
            3 ^ (wordData rest).stepCount * (3 * source + 1) +
              2 ^ cancellation * (wordData rest).constant := by
                rw [pow_succ]
                ring
        _ = 3 ^ (wordData rest).stepCount *
              (2 ^ cancellation * middle) +
              2 ^ cancellation * (wordData rest).constant := by
                rw [step.equation]
        _ = 2 ^ cancellation *
              (3 ^ (wordData rest).stepCount * middle +
                (wordData rest).constant) := by ring
        _ = 2 ^ cancellation *
              (2 ^ (wordData rest).totalShifts * destination) := by
                rw [htail]
        _ = 2 ^ (cancellation + (wordData rest).totalShifts) *
              destination := by
                rw [pow_add]
                ring

/-- Multiplying an odd value by `2^K` leaves the suffix `10...0` modulo
`2^(K+1)`. -/
theorem two_pow_mul_odd_modEq
    (K value : ℕ) (hvalue : Odd value) :
    2 ^ K * value ≡ 2 ^ K [MOD 2 ^ (K + 1)] := by
  rcases hvalue with ⟨q, rfl⟩
  calc
    2 ^ K * (2 * q + 1) = 2 ^ (K + 1) * q + 2 ^ K := by
      rw [pow_succ]
      ring
    _ ≡ 2 ^ K [MOD 2 ^ (K + 1)] := Nat.ModEq.modulus_mul_add

/--
Any two exact realizations of the same cancellation word begin in the same
suffix modulo `2^(K+1)`. The extra bit, compared with aggregate divisibility
modulo `2^K`, records that the final quotient is odd.
-/
theorem realizesWord_source_modEq
    {word : List ℕ} {source₁ source₂ destination₁ destination₂ : ℕ}
    (h₁ : RealizesWord word source₁ destination₁)
    (h₂ : RealizesWord word source₂ destination₂) :
    source₁ ≡ source₂ [MOD 2 ^ ((wordData word).totalShifts + 1)] := by
  let data := wordData word
  have haffine₁ := realizesWord_affine h₁
  have haffine₂ := realizesWord_affine h₂
  have hodd₁ := realizesWord_destination_odd h₁
  have hodd₂ := realizesWord_destination_odd h₂
  have hnum₁ :
      3 ^ data.stepCount * source₁ + data.constant ≡
        2 ^ data.totalShifts
          [MOD 2 ^ (data.totalShifts + 1)] := by
    rw [haffine₁]
    exact two_pow_mul_odd_modEq data.totalShifts destination₁ hodd₁
  have hnum₂ :
      3 ^ data.stepCount * source₂ + data.constant ≡
        2 ^ data.totalShifts
          [MOD 2 ^ (data.totalShifts + 1)] := by
    rw [haffine₂]
    exact two_pow_mul_odd_modEq data.totalShifts destination₂ hodd₂
  have hmul :
      3 ^ data.stepCount * source₁ ≡
        3 ^ data.stepCount * source₂
          [MOD 2 ^ (data.totalShifts + 1)] :=
    Nat.ModEq.add_right_cancel' data.constant (hnum₁.trans hnum₂.symm)
  exact Nat.ModEq.cancel_left_of_coprime
    (Nat.coprime_pow_primes
      (data.totalShifts + 1) data.stepCount
      Nat.prime_two Nat.prime_three (by norm_num))
    hmul

/--
One exact realization generates the entire upward residue class. Increasing
the source by `2^(K+1) * t` preserves every exact cancellation and increases
the final odd destination by `2 * 3^m * t`.
-/
theorem RealizesWord.add_period
    {word : List ℕ} {source destination : ℕ}
    (h : RealizesWord word source destination) (t : ℕ) :
    let data := wordData word
    RealizesWord word
      (source + 2 ^ (data.totalShifts + 1) * t)
      (destination + 2 * 3 ^ data.stepCount * t) := by
  induction word generalizing source t with
  | nil =>
      rcases h with ⟨rfl, hodd⟩
      simp only [wordData, zero_add, pow_zero]
      refine ⟨rfl, hodd.add_even ?_⟩
      exact ⟨t, by ring⟩
  | cons cancellation rest ih =>
      rcases h with ⟨middle, hstep, hrest⟩
      simp only [wordData]
      let tail := wordData rest
      let firstLift := 2 ^ tail.totalShifts * t
      let middleLift := 3 * t
      have hfirst := hstep.add_period firstLift
      have htail := ih hrest middleLift
      refine ⟨middle + 2 ^ (tail.totalShifts + 1) * middleLift, ?_, ?_⟩
      convert hfirst using 1 <;> simp only [tail, firstLift, middleLift]
      · rw [show cancellation + tail.totalShifts + 1 =
          (cancellation + 1) + tail.totalShifts by omega, pow_add]
        ring
      · rw [pow_succ]
        ring
      convert htail using 1
      simp only [middleLift]
      · rw [pow_succ]
        ring

/-- Bits added strictly above the source modulus of a realized word cannot
change that cancellation prefix. A change beginning `gap` bits above
`2^(K+1)` is exactly a periodic lift by `2^gap * high`. -/
theorem RealizesWord.add_highBits
    {word : List ℕ} {source destination : ℕ}
    (h : RealizesWord word source destination) (gap high : ℕ) :
    let data := wordData word
    RealizesWord word
      (source + 2 ^ (data.totalShifts + 1 + gap) * high)
      (destination + 2 * 3 ^ data.stepCount * (2 ^ gap * high)) := by
  let data := wordData word
  have hlift := h.add_period (2 ^ gap * high)
  simp only at hlift ⊢
  convert hlift using 1
  rw [pow_add]
  ring

/--
Above any checked base realization, the realized sources are exactly its
`2^(K+1)`-periodic lifts. The forward direction uses source-suffix uniqueness;
the reverse direction uses `RealizesWord.add_period`.
-/
theorem realizesWord_iff_source_eq_base_add_period
    {word : List ℕ} {base baseDestination source : ℕ}
    (hbase : RealizesWord word base baseDestination)
    (hge : base ≤ source) :
    (∃ destination, RealizesWord word source destination) ↔
      ∃ t, source =
        base + 2 ^ ((wordData word).totalShifts + 1) * t := by
  constructor
  · rintro ⟨destination, hsource⟩
    have hmod := realizesWord_source_modEq hbase hsource
    have hdvd :
        2 ^ ((wordData word).totalShifts + 1) ∣ source - base :=
      (Nat.modEq_iff_dvd' hge).mp hmod
    rcases hdvd with ⟨t, ht⟩
    refine ⟨t, ?_⟩
    omega
  · rintro ⟨t, rfl⟩
    let data := wordData word
    exact ⟨baseDestination + 2 * 3 ^ data.stepCount * t,
      hbase.add_period t⟩

/--
A contracting exact word turns one descending representative into an infinite
descending residue class. This is the local strong-induction cell: every lift
follows the same exact word and lands below its own source.
-/
theorem RealizesWord.add_period_descends
    {word : List ℕ} {source destination : ℕ}
    (h : RealizesWord word source destination)
    (hdescends : destination < source)
    (hcontracts :
      3 ^ (wordData word).stepCount <
        2 ^ (wordData word).totalShifts)
    (t : ℕ) :
    let data := wordData word
    let liftedSource := source + 2 ^ (data.totalShifts + 1) * t
    let liftedDestination := destination + 2 * 3 ^ data.stepCount * t
    RealizesWord word liftedSource liftedDestination ∧
      liftedDestination < liftedSource := by
  let data := wordData word
  have hcontracts' :
      3 ^ data.stepCount < 2 ^ data.totalShifts := by
    simpa only [data] using hcontracts
  have hcoefficient :
      2 * 3 ^ data.stepCount ≤ 2 ^ (data.totalShifts + 1) := by
    rw [pow_succ]
    omega
  have hlift := Nat.mul_le_mul_right t hcoefficient
  have hrealizes :
      RealizesWord word
        (source + 2 ^ (data.totalShifts + 1) * t)
        (destination + 2 * 3 ^ data.stepCount * t) := by
    simpa only [data] using h.add_period t
  have hdescends' :
      destination + 2 * 3 ^ data.stepCount * t <
        source + 2 ^ (data.totalShifts + 1) * t := by
    omega
  simpa only [data] using And.intro hrealizes hdescends'

end Collatz
