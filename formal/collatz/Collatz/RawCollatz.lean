import Collatz.Induction

namespace Collatz

/-!
The exact accelerated certificates are expanded here into the ordinary raw
Collatz relation: an odd step performs `3n+1`, and an even step divides by two.
-/

/-- One ordinary Collatz step, expressed relationally to keep its arithmetic
premises visible. -/
inductive RawCollatzStep : ℕ → ℕ → Prop
  | odd {source : ℕ} (hodd : Odd source) :
      RawCollatzStep source (3 * source + 1)
  | even {source destination : ℕ}
      (heven : Even source) (hequation : source = 2 * destination) :
      RawCollatzStep source destination

/-- Zero or more ordinary Collatz steps. -/
abbrev RawCollatzReaches := Relation.ReflTransGen RawCollatzStep

/-- `2^k * value` reaches `value` by exactly the certified halvings. -/
theorem two_pow_mul_rawCollatzReaches (k value : ℕ) :
    RawCollatzReaches (2 ^ k * value) value := by
  induction k with
  | zero => simpa using (Relation.ReflTransGen.refl : RawCollatzReaches value value)
  | succ k ih =>
      have heven : Even (2 ^ (k + 1) * value) := by
        refine ⟨2 ^ k * value, ?_⟩
        rw [pow_succ]
        ring
      have hstep :
          RawCollatzStep (2 ^ (k + 1) * value) (2 ^ k * value) := by
        apply RawCollatzStep.even heven
        rw [pow_succ]
        ring
      exact (Relation.ReflTransGen.single hstep).trans ih

/-- One exact accelerated step expands into raw `3n+1` and halving steps. -/
theorem ExactStep.rawCollatzReaches
    {source cancellation destination : ℕ}
    (h : ExactStep source cancellation destination) :
    RawCollatzReaches source destination := by
  have hoddStep :
      RawCollatzReaches source (3 * source + 1) :=
    Relation.ReflTransGen.single (RawCollatzStep.odd h.sourceOdd)
  have hhalves :
      RawCollatzReaches (3 * source + 1) destination := by
    rw [h.equation]
    exact two_pow_mul_rawCollatzReaches cancellation destination
  exact hoddStep.trans hhalves

/-- Every exact cancellation word is a valid ordinary Collatz trajectory. -/
theorem RealizesWord.rawCollatzReaches
    {word : List ℕ} {source destination : ℕ}
    (h : RealizesWord word source destination) :
    RawCollatzReaches source destination := by
  induction word generalizing source with
  | nil =>
      rcases h with ⟨rfl, _⟩
      exact Relation.ReflTransGen.refl
  | cons cancellation rest ih =>
      rcases h with ⟨middle, hstep, hrest⟩
      exact hstep.rawCollatzReaches.trans (ih hrest)

/-- Accelerated exact termination therefore implies ordinary termination. -/
theorem ReachesOne.rawCollatzReaches
    {source : ℕ} (h : ReachesOne source) :
    RawCollatzReaches source 1 := by
  rcases h with ⟨word, hword⟩
  exact hword.rawCollatzReaches

/-- If all odd naturals terminate, strong induction through even halvings
proves ordinary Collatz termination for every positive natural. -/
theorem odd_rawCollatzReachesOne_implies_all_positive
    (hodd : ∀ source, Odd source → RawCollatzReaches source 1) :
    ∀ source, 0 < source → RawCollatzReaches source 1 := by
  intro source
  induction source using Nat.strong_induction_on with
  | h source ih =>
      intro hpositive
      rcases Nat.even_or_odd source with heven | hisOdd
      · rcases heven with ⟨half, hhalf⟩
        have hequation : source = 2 * half := by
          rw [two_mul]
          exact hhalf
        have hhalfPositive : 0 < half := by
          omega
        have hhalfSmaller : half < source := by
          omega
        have hstep : RawCollatzStep source half :=
          RawCollatzStep.even ⟨half, hhalf⟩ hequation
        exact (Relation.ReflTransGen.single hstep).trans
          (ih half hhalfSmaller hhalfPositive)
      · exact hodd source hisOdd

/--
The final conditional theorem: a complete, leaf-sound odd suffix tree proves
the ordinary Collatz conjecture for every positive natural number.
-/
theorem completeCoverage_implies_all_positive_rawCollatzReachesOne
    (tree : CoverageTree)
    (hcomplete : tree.Complete)
    (hsound : tree.LeavesSound SolvedOrHasExactDescent 1 1) :
    ∀ source, 0 < source → RawCollatzReaches source 1 := by
  apply odd_rawCollatzReachesOne_implies_all_positive
  intro source hodd
  exact (completeCoverage_implies_odd_reachesOne
    tree hcomplete hsound source hodd).rawCollatzReaches

end Collatz
