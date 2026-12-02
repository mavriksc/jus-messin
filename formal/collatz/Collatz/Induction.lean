import Collatz.CoverageTree

namespace Collatz

/-!
This file connects local exact descent certificates to global accelerated-odd
termination by strong induction. It does not assume that a complete coverage
tree has been found.
-/

/-- An odd source reaches one through a finite exact cancellation word. -/
def ReachesOne (source : ℕ) : Prop :=
  ∃ word, RealizesWord word source 1

/-- Exact cancellation trajectories concatenate. -/
theorem RealizesWord.append
    {first second : List ℕ} {source middle destination : ℕ}
    (hfirst : RealizesWord first source middle)
    (hsecond : RealizesWord second middle destination) :
    RealizesWord (first ++ second) source destination := by
  induction first generalizing source with
  | nil =>
      rcases hfirst with ⟨rfl, _⟩
      exact hsecond
  | cons cancellation rest ih =>
      rcases hfirst with ⟨next, hstep, hrest⟩
      exact ⟨next, hstep, ih hrest⟩

/-- One is already terminal via the empty cancellation word. -/
theorem reachesOne_one : ReachesOne 1 := by
  exact ⟨[], rfl, by norm_num [Odd]⟩

/--
If every odd source above one has an exact trajectory to a lower odd source,
then every odd source reaches one. This is the strong-induction attachment
that each coverage leaf is designed to provide.
-/
theorem exactDescent_implies_reachesOne
    (hdescent : ∀ source, Odd source → 1 < source → HasExactDescent source) :
    ∀ source, Odd source → ReachesOne source := by
  intro source
  induction source using Nat.strong_induction_on with
  | h source ih =>
      intro hodd
      by_cases hone : source = 1
      · simpa [hone] using reachesOne_one
      · have hpositive : 0 < source := by
          rcases hodd with ⟨q, hq⟩
          omega
        have haboveOne : 1 < source := by omega
        rcases hdescent source hodd haboveOne with
          ⟨firstWord, lower, hfirst, hlower⟩
        have hlowerOdd := realizesWord_destination_odd hfirst
        rcases ih lower hlower hlowerOdd with ⟨tailWord, htail⟩
        exact ⟨firstWord ++ tailWord, hfirst.append htail⟩

/-- Odd naturals are exactly the root upward residue class `1 mod 2`. -/
theorem odd_iff_inRootResidueClass (source : ℕ) :
    Odd source ↔ InResidueClass 1 1 source := by
  constructor
  · rintro ⟨q, hq⟩
    exact ⟨q, by simpa [pow_one, add_comm] using hq⟩
  · rintro ⟨q, hq⟩
    exact ⟨q, by simpa [pow_one, add_comm] using hq⟩

/--
A complete coverage tree with checked local descent leaves proves accelerated
termination for every odd natural number. An unresolved generated tree cannot
supply `hcomplete`, so this theorem cannot hide a frontier.
-/
theorem completeCoverage_implies_odd_reachesOne
    (tree : CoverageTree)
    (hcomplete : tree.Complete)
    (hsound : tree.LeavesSound SolvedOrHasExactDescent 1 1) :
    ∀ source, Odd source → ReachesOne source := by
  apply exactDescent_implies_reachesOne
  intro source hodd haboveOne
  have hroot : InResidueClass 1 1 source :=
    (odd_iff_inRootResidueClass source).1 hodd
  rcases tree.proves_root hcomplete hsound hroot with hone | hdescent
  · omega
  · exact hdescent

end Collatz
