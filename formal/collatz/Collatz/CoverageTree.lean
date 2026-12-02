import Collatz.ExactWord

namespace Collatz

/-!
An adaptive coverage tree partitions a residue class by prepending one binary
suffix bit. Certified leaves carry a local theorem; open leaves remain an
explicit unproved frontier.
-/

/-- The upward natural-number residue class `residue + 2^width * q`. -/
def InResidueClass (width residue value : ℕ) : Prop :=
  ∃ q, value = residue + 2 ^ width * q

/-- No natural number can remain on the suffixes `1`, `11`, `111`, ...
forever.  Their compatible 2-adic limit is `-1`, but at width `value + 1`
the all-ones residue already lies strictly above `value`. -/
theorem eventually_not_in_allOnesClass (value : ℕ) :
    ∃ width, ¬InResidueClass width (2 ^ width - 1) value := by
  refine ⟨value + 1, ?_⟩
  intro hmember
  rcases hmember with ⟨q, hq⟩
  have hpower : value + 1 < 2 ^ (value + 1) := Nat.lt_two_pow_self
  have hresidue : value < 2 ^ (value + 1) - 1 := by omega
  omega

theorem not_in_allOnesClass_forever (value : ℕ) :
    ¬∀ width, InResidueClass width (2 ^ width - 1) value := by
  rintro hforever
  obtain ⟨width, hnot⟩ := eventually_not_in_allOnesClass value
  exact hnot (hforever width)

/-- A residue class is exactly the disjoint union of its two one-bit refinements. -/
theorem inResidueClass_split (width residue value : ℕ) :
    InResidueClass width residue value ↔
      InResidueClass (width + 1) residue value ∨
        InResidueClass (width + 1) (residue + 2 ^ width) value := by
  constructor
  · rintro ⟨q, rfl⟩
    rcases Nat.even_or_odd' q with ⟨t, ht | ht⟩
    · left
      refine ⟨t, ?_⟩
      rw [ht, pow_succ]
      ring
    · right
      refine ⟨t, ?_⟩
      rw [ht, pow_succ]
      ring
  · rintro (⟨q, hq⟩ | ⟨q, hq⟩)
    · refine ⟨2 * q, ?_⟩
      rw [hq, pow_succ]
      ring
    · refine ⟨2 * q + 1, ?_⟩
      rw [hq, pow_succ]
      ring

/-- The two refinements never contain the same natural number. -/
theorem inResidueClass_split_disjoint (width residue value : ℕ) :
    ¬(InResidueClass (width + 1) residue value ∧
      InResidueClass (width + 1) (residue + 2 ^ width) value) := by
  rintro ⟨⟨q, hq⟩, ⟨t, ht⟩⟩
  have hterms :
      2 ^ (width + 1) * q =
        2 ^ width + 2 ^ (width + 1) * t := by
    omega
  have hfactor :
      2 ^ width * (2 * q) = 2 ^ width * (2 * t + 1) := by
    calc
      2 ^ width * (2 * q) = 2 ^ (width + 1) * q := by
        rw [pow_succ]
        ring
      _ = 2 ^ width + 2 ^ (width + 1) * t := hterms
      _ = 2 ^ width * (2 * t + 1) := by
        rw [pow_succ]
        ring
  have := Nat.mul_left_cancel (Nat.two_pow_pos width) hfactor
  omega

/-- Shape of a generated adaptive proof tree. -/
inductive CoverageTree where
  | certified
  | unresolved
  | split (zeroBranch oneBranch : CoverageTree)
  deriving Repr, DecidableEq

/-- A tree is complete exactly when it has no open frontier leaves. -/
def CoverageTree.Complete : CoverageTree → Prop
  | .certified => True
  | .unresolved => False
  | .split zeroBranch oneBranch =>
      zeroBranch.Complete ∧ oneBranch.Complete

/-- Membership in one of the tree's certified leaves. -/
def CoverageTree.AcceptsAt : CoverageTree → ℕ → ℕ → ℕ → Prop
  | .certified, width, residue, value => InResidueClass width residue value
  | .unresolved, _, _, _ => False
  | .split zeroBranch oneBranch, width, residue, value =>
      zeroBranch.AcceptsAt (width + 1) residue value ∨
        oneBranch.AcceptsAt (width + 1) (residue + 2 ^ width) value

/-- Local proof obligations attached to every certified leaf. -/
def CoverageTree.LeavesSound
    (property : ℕ → Prop) : CoverageTree → ℕ → ℕ → Prop
  | .certified, width, residue =>
      ∀ value, InResidueClass width residue value → property value
  | .unresolved, _, _ => True
  | .split zeroBranch oneBranch, width, residue =>
      zeroBranch.LeavesSound property (width + 1) residue ∧
        oneBranch.LeavesSound property (width + 1) (residue + 2 ^ width)

theorem CoverageTree.acceptsAt_implies_rootMembership
    {tree : CoverageTree} {width residue value : ℕ}
    (h : tree.AcceptsAt width residue value) :
    InResidueClass width residue value := by
  induction tree generalizing width residue with
  | certified => exact h
  | unresolved => exact False.elim h
  | split zeroBranch oneBranch zeroIH oneIH =>
      rcases h with hzero | hone
      · exact (inResidueClass_split width residue value).2
          (Or.inl (zeroIH hzero))
      · exact (inResidueClass_split width residue value).2
          (Or.inr (oneIH hone))

/-- A complete structurally valid tree covers its entire root residue class. -/
theorem CoverageTree.complete_acceptsAt_iff
    {tree : CoverageTree} {width residue value : ℕ}
    (hcomplete : tree.Complete) :
    tree.AcceptsAt width residue value ↔
      InResidueClass width residue value := by
  induction tree generalizing width residue with
  | certified => rfl
  | unresolved => exact False.elim hcomplete
  | split zeroBranch oneBranch zeroIH oneIH =>
      change zeroBranch.Complete ∧ oneBranch.Complete at hcomplete
      change
        zeroBranch.AcceptsAt (width + 1) residue value ∨
            oneBranch.AcceptsAt (width + 1) (residue + 2 ^ width) value ↔ _
      rw [zeroIH hcomplete.1, oneIH hcomplete.2,
        inResidueClass_split width residue value]

/-- If all leaves are certified and their local obligations are sound, the
root class satisfies the desired property. -/
theorem CoverageTree.proves_root
    {tree : CoverageTree} {property : ℕ → Prop} {width residue value : ℕ}
    (hcomplete : tree.Complete)
    (hsound : tree.LeavesSound property width residue)
    (hvalue : InResidueClass width residue value) : property value := by
  induction tree generalizing width residue with
  | certified => exact hsound value hvalue
  | unresolved => exact False.elim hcomplete
  | split zeroBranch oneBranch zeroIH oneIH =>
      change zeroBranch.Complete ∧ oneBranch.Complete at hcomplete
      change
        zeroBranch.LeavesSound property (width + 1) residue ∧
          oneBranch.LeavesSound property (width + 1) (residue + 2 ^ width)
        at hsound
      rcases (inResidueClass_split width residue value).1 hvalue with hzero | hone
      · exact zeroIH hcomplete.1 hsound.1 hzero
      · exact oneIH hcomplete.2 hsound.2 hone

/-- The local strong-induction property sought at coverage leaves. -/
def HasExactDescent (source : ℕ) : Prop :=
  ∃ word destination,
    RealizesWord word source destination ∧ destination < source

/-- The induction base `1`, or an exact attachment to a lower odd value. -/
def SolvedOrHasExactDescent (source : ℕ) : Prop :=
  source = 1 ∨ HasExactDescent source

/--
If a suffix node is at least as fine as a checked word's `2^(K+1)` period,
every member of that node is one of the certificate's periodic lifts.
-/
theorem exactCertificate_covers_finer_residue
    {word : List ℕ} {source destination width : ℕ}
    (hrealizes : RealizesWord word source destination)
    (hdescends : destination < source)
    (hcontracts :
      3 ^ (wordData word).stepCount <
        2 ^ (wordData word).totalShifts)
    (hwidth : (wordData word).totalShifts + 1 ≤ width) :
    ∀ value, InResidueClass width source value → HasExactDescent value := by
  intro value
  rintro ⟨q, rfl⟩
  let periodWidth := (wordData word).totalShifts + 1
  let lift := 2 ^ (width - periodWidth) * q
  have hperiod :
      2 ^ width * q = 2 ^ periodWidth * lift := by
    calc
      2 ^ width * q =
          (2 ^ periodWidth * 2 ^ (width - periodWidth)) * q := by
            rw [← pow_add, Nat.add_sub_of_le hwidth]
      _ = 2 ^ periodWidth * lift := by
            simp only [lift]
            ring
  have hlift :=
    hrealizes.add_period_descends hdescends hcontracts lift
  refine ⟨word,
    destination + 2 * 3 ^ (wordData word).stepCount * lift, ?_, ?_⟩
  · simpa only [periodWidth, hperiod] using hlift.1
  · simpa only [periodWidth, hperiod] using hlift.2

/-- A checked certificate directly discharges a certified leaf obligation. -/
theorem certifiedLeaf_sound_of_exactCertificate
    {word : List ℕ} {source destination width : ℕ}
    (hrealizes : RealizesWord word source destination)
    (hdescends : destination < source)
    (hcontracts :
      3 ^ (wordData word).stepCount <
        2 ^ (wordData word).totalShifts)
    (hwidth : (wordData word).totalShifts + 1 ≤ width) :
    CoverageTree.LeavesSound HasExactDescent
      .certified width source :=
  exactCertificate_covers_finer_residue
    hrealizes hdescends hcontracts hwidth

/--
For the suffix `1 mod 2^width`, the literal value `1` is the solved induction
base. Every other member is an upward lift of `1 + 2^width`.
-/
theorem residueOneCertificate_covers_leaf
    {word : List ℕ} {destination width : ℕ}
    (hrealizes : RealizesWord word (1 + 2 ^ width) destination)
    (hdescends : destination < 1 + 2 ^ width)
    (hcontracts :
      3 ^ (wordData word).stepCount <
        2 ^ (wordData word).totalShifts)
    (hwidth : (wordData word).totalShifts + 1 ≤ width) :
    CoverageTree.LeavesSound SolvedOrHasExactDescent
      .certified width 1 := by
  intro value
  rintro ⟨q, rfl⟩
  cases q with
  | zero => exact Or.inl (by simp)
  | succ t =>
      right
      apply exactCertificate_covers_finer_residue
        hrealizes hdescends hcontracts hwidth
      refine ⟨t, ?_⟩
      ring

/-- Ordinary certified leaves also satisfy the base-aware root property. -/
theorem certifiedLeaf_sound_or_base_of_exactCertificate
    {word : List ℕ} {source destination width : ℕ}
    (hrealizes : RealizesWord word source destination)
    (hdescends : destination < source)
    (hcontracts :
      3 ^ (wordData word).stepCount <
        2 ^ (wordData word).totalShifts)
    (hwidth : (wordData word).totalShifts + 1 ≤ width) :
    CoverageTree.LeavesSound SolvedOrHasExactDescent
      .certified width source := by
  intro value hvalue
  exact Or.inr <|
    exactCertificate_covers_finer_residue
      hrealizes hdescends hcontracts hwidth value hvalue

end Collatz
