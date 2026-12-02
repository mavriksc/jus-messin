import Collatz.CoverageTree

namespace Collatz

/-! Small checked examples showing how generated certificates enter the proof layer. -/

/-- The accelerated trajectory `3 → 5 → 1` realizes cancellation word `[1, 4]`. -/
theorem three_realizes_one_four : RealizesWord [1, 4] 3 1 := by
  refine ⟨5, ?_, ?_⟩
  · exact ⟨by norm_num [Odd], by norm_num, by norm_num [Odd]⟩
  · refine ⟨1, ?_, ?_⟩
    · exact ⟨by norm_num [Odd], by norm_num, by norm_num [Odd]⟩
    · exact ⟨rfl, by norm_num [Odd]⟩

/-- Every source at least three realizing `[1, 4]` is exactly `3 mod 64`,
and every nonnegative lift `3 + 64t` realizes that exact word. -/
theorem realizes_one_four_iff_source_mod_sixty_four
    {source : ℕ} (hge : 3 ≤ source) :
    (∃ destination, RealizesWord [1, 4] source destination) ↔
      ∃ t, source = 3 + 64 * t := by
  simpa [wordData] using
    realizesWord_iff_source_eq_base_add_period three_realizes_one_four hge

/-- The whole class `3 + 64t` follows `[1,4]` to `1 + 18t`, which is lower
than its own source. -/
theorem one_four_class_descends (t : ℕ) :
    RealizesWord [1, 4] (3 + 64 * t) (1 + 18 * t) ∧
      1 + 18 * t < 3 + 64 * t := by
  simpa [wordData] using
    three_realizes_one_four.add_period_descends
      (by norm_num) (by norm_num [wordData]) t

/-- The `3 mod 64` node discharges a base-aware certified-leaf obligation. -/
theorem one_four_leaf_sound :
    CoverageTree.LeavesSound SolvedOrHasExactDescent
      .certified 6 3 :=
  certifiedLeaf_sound_or_base_of_exactCertificate
    three_realizes_one_four (by norm_num) (by norm_num [wordData]) (by norm_num [wordData])

/-- The representative `65` of the nonterminal part of `1 mod 64` follows
`[2,2]` through `65 → 49 → 37`. -/
theorem sixty_five_realizes_two_two : RealizesWord [2, 2] 65 37 := by
  refine ⟨49, ?_, ?_⟩
  · exact ⟨by norm_num [Odd], by norm_num, by norm_num [Odd]⟩
  · refine ⟨37, ?_, ?_⟩
    · exact ⟨by norm_num [Odd], by norm_num, by norm_num [Odd]⟩
    · exact ⟨rfl, by norm_num [Odd]⟩

/-- `1 mod 64` is leaf-sound: `1` is solved and every larger member follows
the exact contracting word seeded by `65`. -/
theorem residue_one_mod_sixty_four_leaf_sound :
    CoverageTree.LeavesSound SolvedOrHasExactDescent
      .certified 6 1 :=
  residueOneCertificate_covers_leaf
    sixty_five_realizes_two_two (by norm_num) (by norm_num [wordData]) (by norm_num [wordData])

/-! The same proof shape emitted by the Kotlin Lean-source generator. -/

def generatedStyleFixture : CoverageTree :=
  .split .certified .unresolved

theorem generatedStyleFixture_leavesSound :
    generatedStyleFixture.LeavesSound SolvedOrHasExactDescent 5 1 := by
  dsimp only [generatedStyleFixture, CoverageTree.LeavesSound]
  exact ⟨residue_one_mod_sixty_four_leaf_sound, True.intro⟩

theorem generatedStyleFixture_incomplete :
    ¬generatedStyleFixture.Complete := by
  simp [generatedStyleFixture, CoverageTree.Complete]

end Collatz
