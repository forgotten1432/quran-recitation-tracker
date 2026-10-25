import unittest

from app.align import compare_words
from app.quran import words_match


class QuranAlignmentTests(unittest.TestCase):
    def test_uthmani_and_imlai_alif_spellings_match(self) -> None:
        self.assertTrue(words_match("ٱللَّهِ", "اللَّهِ"))
        self.assertTrue(words_match("ٱلْعَٰلَمِينَ", "الْعَالَمِينَ"))
        self.assertTrue(words_match("ٱلرَّحْمَٰنِ", "الرَّحْمَنِ"))

    def test_orthographic_variants_do_not_create_haraka_errors(self) -> None:
        feedback = compare_words(["ٱلرَّحْمَٰنِ"], ["الرَّحْمَنِ"])

        self.assertEqual("correct", feedback[0]["status"])

    def test_short_vowel_difference_is_still_reported(self) -> None:
        feedback = compare_words(["بِسْمِ"], ["بَسْمِ"])

        self.assertEqual("haraka_error", feedback[0]["status"])
        self.assertEqual([0], [error["letterIndex"] for error in feedback[0]["markErrors"]])

    def test_skipped_word_keeps_following_alignment(self) -> None:
        feedback = compare_words(["أَلِفٌ", "بَاءٌ", "جِيمٌ"], ["أَلِفٌ", "جِيمٌ"])

        self.assertEqual(["correct", "missing", "correct"], [item["status"] for item in feedback])


if __name__ == "__main__":
    unittest.main()
