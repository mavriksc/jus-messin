import Mathlib

namespace Collatz

/-!
The raw Collatz operation is kept visible here: multiplication by three is a
left shift plus the original value, and the final addition by one resolves a
suffix of one bits into the same-length suffix of zero bits.
-/

/-- `x` ends in exactly `k` one bits, preceded by a zero bit. -/
def HasExactlyTrailingOnes (x k : ℕ) : Prop :=
  ∃ q : ℕ, x = 2 ^ (k + 1) * q + (2 ^ k - 1)

/-- `y` contains exactly `k` factors of two: the remaining factor is odd. -/
def HasExactPowerOfTwo (y k : ℕ) : Prop :=
  ∃ q : ℕ, y = 2 ^ k * (2 * q + 1)

/-- Multiplication by three really is shift, self-add. -/
theorem three_mul_as_shift_add (n : ℕ) :
    3 * n = (n <<< 1) + n := by
  simp [Nat.shiftLeft_eq]
  omega

/--
Adding one flips an exact trailing clump of `k` ones to `k` zeros and leaves
an odd quotient. This is the arithmetic meaning of
`v₂(x + 1) = trailingOnes(x)`.
-/
theorem final_addition_resolves_trailing_ones (x k : ℕ) :
    HasExactlyTrailingOnes x k ↔ HasExactPowerOfTwo (x + 1) k := by
  constructor
  · rintro ⟨q, rfl⟩
    refine ⟨q, ?_⟩
    calc
      2 ^ (k + 1) * q + (2 ^ k - 1) + 1 =
          2 ^ (k + 1) * q + 2 ^ k := by
            rw [Nat.add_assoc, Nat.sub_add_cancel Nat.one_le_two_pow]
      _ = 2 ^ k * (2 * q + 1) := by
            rw [pow_succ]
            ring
  · rintro ⟨q, hq⟩
    refine ⟨q, ?_⟩
    have hsuffix :
        2 ^ (k + 1) * q + (2 ^ k - 1) + 1 =
          2 ^ k * (2 * q + 1) := by
      calc
        2 ^ (k + 1) * q + (2 ^ k - 1) + 1 =
            2 ^ (k + 1) * q + 2 ^ k := by
              rw [Nat.add_assoc, Nat.sub_add_cancel Nat.one_le_two_pow]
        _ = 2 ^ k * (2 * q + 1) := by
              rw [pow_succ]
              ring
    omega

/-- The bit-clump identity specialized to the raw Collatz numerator. -/
theorem three_n_plus_one_cancellation (n k : ℕ) :
    HasExactlyTrailingOnes (3 * n) k ↔
      HasExactPowerOfTwo (3 * n + 1) k :=
  final_addition_resolves_trailing_ones (3 * n) k

/-- Perturbing a source only at least one bit above its exact cancellation
cannot change that cancellation. -/
theorem highBitPerturbation_preserves_exactPower
    (n k gap high : ℕ)
    (h : HasExactPowerOfTwo (3 * n + 1) k) :
    HasExactPowerOfTwo
      (3 * (n + 2 ^ (k + gap + 1) * high) + 1) k := by
  rcases h with ⟨q, hq⟩
  refine ⟨q + 3 * 2 ^ gap * high, ?_⟩
  calc
    3 * (n + 2 ^ (k + gap + 1) * high) + 1 =
        (3 * n + 1) + 3 * 2 ^ (k + gap + 1) * high := by ring
    _ = 2 ^ k * (2 * q + 1) + 3 * 2 ^ (k + gap + 1) * high := by
      rw [hq]
    _ = 2 ^ k * (2 * (q + 3 * 2 ^ gap * high) + 1) := by
      rw [show k + gap + 1 = k + (gap + 1) by omega, pow_add, pow_succ]
      ring

/-- If the base cancellation lies strictly above the first changed bit, an
odd perturbation makes that changed bit the lifted source's exact
cancellation boundary. -/
theorem lowerBitPerturbation_sets_exactPower
    (n d gap high : ℕ)
    (h : HasExactPowerOfTwo (3 * n + 1) (d + gap + 1))
    (hhigh : Odd high) :
    HasExactPowerOfTwo
      (3 * (n + 2 ^ d * high) + 1) d := by
  rcases h with ⟨q, hq⟩
  rcases hhigh with ⟨v, rfl⟩
  refine ⟨2 ^ gap * (2 * q + 1) + 3 * v + 1, ?_⟩
  calc
    3 * (n + 2 ^ d * (2 * v + 1)) + 1 =
        (3 * n + 1) + 3 * 2 ^ d * (2 * v + 1) := by ring
    _ = 2 ^ (d + gap + 1) * (2 * q + 1) +
          3 * 2 ^ d * (2 * v + 1) := by rw [hq]
    _ = 2 ^ d *
          (2 * (2 ^ gap * (2 * q + 1) + 3 * v + 1) + 1) := by
      rw [show d + gap + 1 = d + (gap + 1) by omega, pow_add, pow_succ]
      ring

/-- If the base cancellation lands exactly on the first changed bit, adding
an odd high part forces at least one additional factor of two. -/
theorem boundaryBitPerturbation_adds_factor
    (n d high : ℕ)
    (h : HasExactPowerOfTwo (3 * n + 1) d)
    (hhigh : Odd high) :
    2 ^ (d + 1) ∣ 3 * (n + 2 ^ d * high) + 1 := by
  rcases h with ⟨q, hq⟩
  rcases hhigh with ⟨v, rfl⟩
  refine ⟨q + 3 * v + 2, ?_⟩
  calc
    3 * (n + 2 ^ d * (2 * v + 1)) + 1 =
        (3 * n + 1) + 3 * 2 ^ d * (2 * v + 1) := by ring
    _ = 2 ^ d * (2 * q + 1) + 3 * 2 ^ d * (2 * v + 1) := by rw [hq]
    _ = 2 ^ (d + 1) * (q + 3 * v + 2) := by
      rw [pow_succ]
      ring

/-- Therefore the boundary perturbation cannot retain exact cancellation
`d`; its cancellation is strictly larger. -/
theorem boundaryBitPerturbation_not_exactPower
    (n d high : ℕ)
    (h : HasExactPowerOfTwo (3 * n + 1) d)
    (hhigh : Odd high) :
    ¬HasExactPowerOfTwo (3 * (n + 2 ^ d * high) + 1) d := by
  intro hexact
  rcases hexact with ⟨r, hr⟩
  rcases boundaryBitPerturbation_adds_factor n d high h hhigh with ⟨t, ht⟩
  have heq : 2 ^ d * (2 * r + 1) = 2 ^ d * (2 * t) := by
    calc
      2 ^ d * (2 * r + 1) = 3 * (n + 2 ^ d * high) + 1 := hr.symm
      _ = 2 ^ (d + 1) * t := ht
      _ = 2 ^ d * (2 * t) := by rw [pow_succ]; ring
  have := Nat.mul_left_cancel (Nat.two_pow_pos d) heq
  omega

end Collatz
