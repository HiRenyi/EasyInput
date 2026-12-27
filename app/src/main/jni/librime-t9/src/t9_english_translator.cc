#include "t9_english_translator.h"
#ifndef T9_ALGO_ONLY_BUILD
#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <fstream>
#include <map>
#include <set>
#include <rime/deployer.h>
#include <rime/segmentation.h>
#include <rime/service.h>

namespace rime {
namespace {
// Four keys or more, or a mixed word (B站, T恤): shorter English words (go, the, she) stay after the Chinese
// candidates, where every common 2–3-key Chinese prefix would otherwise show one.
bool T9EnglishSlotted(const Phrase& phrase) {
  const string& text = phrase.text();
  return phrase.end() - phrase.start() >= 4 ||
         std::any_of(text.begin(), text.end(), [](char c) { return static_cast<unsigned char>(c) >= 0x80; });
}
// 2026-12-06 GitHub #871 (九键按 65 首屏没有 ok): English words of three letters or fewer and how common they are in
// Chinese text (cyime_english_weights.txt: lowercase word, count on the Chinese dictionary's scale), only those at
// least as common as its common line (the median count of base.dict's two-character words: ok, app, bug, you).
// Loaded once from the deployed set in use (the shared data directory); prepareChineseDictionaries ships the file.
// Empty when the file is missing: short words then stay as before.
const std::map<string, double>& CommonShortWords() {
  static const std::map<string, double> words = [] {
    std::map<string, double> result;
    std::ifstream in((Service::instance().deployer().shared_data_dir / "cyime_english_weights.txt").string());
    double common = 0;
    std::vector<std::pair<string, double>> rows;
    for (string line; std::getline(in, line);) {
      if (line.rfind("#! common\t", 0) == 0) { common = std::atof(line.c_str() + 10); continue; }
      const auto tab = line.find('\t');
      if (line.empty() || line[0] == '#' || tab == string::npos || tab > 3) continue;
      const string word = line.substr(0, tab);
      if (std::all_of(word.begin(), word.end(), [](char c) { return c >= 'a' && c <= 'z'; }))
        rows.emplace_back(word, std::atof(line.c_str() + tab + 1));
    }
    if (common > 0) for (const auto& row : rows) if (row.second >= common) result.insert(row);
    return result;
  }();
  return words;
}
// A short English word typed letter for letter (one key per letter, ok for OJ), common in Chinese text and at least
// min_count. Not an abbreviation's expansion (Windows Media Video for wmv, User ID for uid).
string CommonShortWord(const Phrase& phrase, double min_count) {
  const size_t keys = phrase.end() - phrase.start();
  const string& text = phrase.text();
  if (keys >= 4 || text.size() != keys) return {};
  string key;
  for (char c : text) {
    if (c >= 'A' && c <= 'Z') c = static_cast<char>(c - 'A' + 'a');
    if (c < 'a' || c > 'z') return {};
    key += c;
  }
  const auto& words = CommonShortWords();
  const auto it = words.find(key);
  return it != words.end() && it->second >= min_count ? key : string();
}
bool HasHan(const string& text) {
  // A UTF-8 lead byte of U+4E00..U+9FFF (CJK unified ideographs).
  return std::any_of(text.begin(), text.end(), [](char c) {
    const auto b = static_cast<unsigned char>(c);
    return b >= 0xE4 && b <= 0xE9;
  });
}
class EnglishLearningTranslation : public CacheTranslation {
 public:
  // common_short_quality <= -1e9: off.
  EnglishLearningTranslation(an<Translation> source, double exact_quality, double common_short_quality,
                             double common_short_min)
      : CacheTranslation(source), exact_quality_(exact_quality), common_short_quality_(common_short_quality),
        common_short_min_(common_short_min) {}
  an<Candidate> Peek() override {
    auto candidate = CacheTranslation::Peek();
    auto phrase = As<Phrase>(candidate);
    // 2026-11-11「都按权重算」: a mixed word (B站, 哆啦A梦; Han characters with letters) typed in full is a whole word
    // like an exact Chinese phrase, 1 + its weight, which comes from public-corpus counts on the Chinese scale
    // (data/cyime_mixed_word_counts.tsv). Before, every one got exact_quality and was placed 6th, off the bar.
    if (phrase && phrase->entry().commit_count <= 0 && phrase->type() == "table" && HasHan(phrase->text())) {
      phrase->set_quality(1.0 + std::exp(phrase->weight()));
      return candidate;
    }
    if (phrase && exact_quality_ > -1e9 && phrase->entry().commit_count <= 0 &&
        (phrase->type() == "table" || phrase->type() == "user_table") && T9EnglishSlotted(*phrase)) {
      // exact_quality: a whole word not learned yet comes right after the fully spelled Chinese words, among
      // the candidates cyime_candidate_policy places (candidate_policy.cc); completions keep theirs.
      phrase->set_quality(exact_quality_);
    }
    // 2026-12-07 GitHub #871 (14 键打 ok 的两个键，翻 300 个也没有): 14 keys' short words keep quality -1, after every
    // Chinese candidate. One common in Chinese text, typed letter for letter, gets common_short_quality instead (14
    // keys: 0.2, as every short word has on nine keys): before the guessed abbreviations (评价 for OJ, about 0.001),
    // still after Chinese spelling every key in full (above 1). Only raised, never lowered; one spelling per word.
    if (phrase && common_short_quality_ > -1e9 && phrase->entry().commit_count <= 0 &&
        (phrase->type() == "table" || phrase->type() == "user_table") && phrase->quality() < common_short_quality_ &&
        ShortSlot(phrase)) {
      phrase->set_quality(common_short_quality_);
    }
    if (phrase && phrase->type() == "user_table" && phrase->entry().commit_count > 0) {
      // Learned whole words have full coverage, just like exact Chinese phrases.
      // Keep Rime's frequency/recency probability: repeated choices progressively
      // overtake joint sentences, with no word-specific rule or reserved rank.
      phrase->set_quality(std::max(phrase->quality(), 1.0 + std::exp(phrase->weight())));
    }
    return candidate;
  }

 private:
  // One spelling per word: the first of OK / ok the dictionary gives is raised, the others keep initial_quality, so
  // two forms of one word do not both go before the Chinese guesses.
  bool ShortSlot(const an<Phrase>& phrase) {
    const string key = CommonShortWord(*phrase, common_short_min_);
    if (key.empty()) return false;
    const auto placed = short_slotted_.emplace(key, phrase.get()).first;
    return placed->second == phrase.get();
  }
  double exact_quality_;
  double common_short_quality_;
  double common_short_min_;
  std::map<string, const Phrase*> short_slotted_;
};
}  // namespace
an<Translation> T9EnglishTranslator::Query(const string& input, const Segment& segment) {
  auto lower_of = [](const string& s) {
    string out(s);
    for (char& c : out) {
      if (c >= 'A' && c <= 'Z') c = static_cast<char>(c - 'A' + 'a');
    }
    return out;
  };
  an<Translation> exact =
      New<EnglishLearningTranslation>(TableTranslator::Query(input, segment), exact_quality_,
                                      common_short_quality_, common_short_min_count_);
  vector<an<Candidate>> words;
  std::set<string> exact_lower;
  if (exact_quality_ > -1e9 && exact && !exact->exhausted()) {
    // Rime merges translations by the quality of each one's next candidate, so a lower-quality word ahead of a
    // slotted one (bit before A股 for 248) kept that one after every Chinese candidate: order the whole words by
    // quality and dictionary weight first (only exact matches of the typed keys, a handful).
    for (; words.size() < 64 && !exact->exhausted(); exact->Next()) words.push_back(exact->Peek());
    std::stable_sort(words.begin(), words.end(), [](const an<Candidate>& a, const an<Candidate>& b) {
      if (a->quality() != b->quality()) return a->quality() > b->quality();
      const auto pa = As<Phrase>(Candidate::GetGenuineCandidate(a));
      const auto pb = As<Phrase>(Candidate::GetGenuineCandidate(b));
      const double wa = pa ? pa->weight() : -1e9;
      const double wb = pb ? pb->weight() : -1e9;
      return wa > wb;
    });
    // Cap high-priority unlearned exact/short slots so English never crowds Chinese out of CandidatePolicy's head_.
    int exact_boosted = 0;
    int short_boosted = 0;
    for (auto& word : words) {
      exact_lower.insert(lower_of(word->text()));
      auto phrase = As<Phrase>(Candidate::GetGenuineCandidate(word));
      if (!phrase || phrase->entry().commit_count > 0 || HasHan(phrase->text())) continue;
      if (exact_quality_ > 1.5 && phrase->quality() >= exact_quality_ - 1e-6) {
        if (++exact_boosted > 3) phrase->set_quality(initial_quality_);
      } else if (common_short_quality_ > 1.5 && phrase->quality() >= common_short_quality_ - 1e-6) {
        if (++short_boosted > 2) phrase->set_quality(initial_quality_);
      }
    }
  }
  // CyIME: top common words starting with the typed keys, sorted by dictionary weight so prefix completion
  // pops up standard English & technical words (e.g. QUEEG -> WireGuard, TEBBU -> tennis) from 5 keys on.
  vector<an<Candidate>> promoted_completions;
  vector<an<Candidate>> tail_completions;
  if (completion_limit_ > 0 && input.size() >= 4 && input.size() <= 32 &&
      input.find_first_not_of(completion_keys_) == string::npos && segment.HasAnyTagIn(tags_) &&
      dict_ && dict_->loaded()) {
    DictEntryIterator iter;
    dict_->LookupWords(&iter, input, true, 128, &blacklist());
    vector<an<DictEntry>> candidates;
    for (; !iter.exhausted() && candidates.size() < 128; iter.Next()) {
      auto entry = iter.Peek();
      if (!entry || entry->remaining_code_length <= 0) continue;
      candidates.push_back(New<DictEntry>(*entry));
    }
    std::stable_sort(candidates.begin(), candidates.end(), [](const an<DictEntry>& a, const an<DictEntry>& b) {
      if (a->weight != b->weight) return a->weight > b->weight;
      return a->remaining_code_length < b->remaining_code_length;
    });
    const bool promote_completions =
        completion_quality_ > -1e9 && input.size() >= static_cast<size_t>(std::max(1, completion_min_keys_));
    std::set<string> seen_comp = exact_lower;
    int taken = 0;
    for (auto& word : candidates) {
      if (taken >= completion_limit_) break;
      const string key = lower_of(word->text);
      if (!seen_comp.insert(key).second) continue;
      word->comment.clear();
      auto phrase = New<Phrase>(language(), "completion", segment.start,
                                segment.start + input.size(), word);
      if (promote_completions && taken < 2) {
        phrase->set_quality(completion_quality_);
        promoted_completions.push_back(phrase);
      } else {
        phrase->set_quality(initial_quality_ - 0.5);
        tail_completions.push_back(phrase);
      }
      ++taken;
    }
  }
  if (!words.empty() || !promoted_completions.empty() || !tail_completions.empty()) {
    auto combined = New<FifoTranslation>();
    vector<an<Candidate>> high;
    vector<an<Candidate>> low;
    for (auto& w : words) {
      if (w->quality() > initial_quality_) high.push_back(w);
      else low.push_back(w);
    }
    for (auto& c : promoted_completions) high.push_back(c);
    std::stable_sort(high.begin(), high.end(), [](const an<Candidate>& a, const an<Candidate>& b) {
      return a->quality() > b->quality();
    });
    for (auto& c : high) combined->Append(c);
    for (auto& c : low) combined->Append(c);
    for (auto& c : tail_completions) combined->Append(c);
    exact = (exact && !exact->exhausted())
                ? an<Translation>(New<DistinctTranslation>(combined + exact))
                : an<Translation>(combined);
  }
  // Bounded exact prefix lookups, never scan the word list or enumerate letter
  // combinations. Learned full codes naturally come back through the base query.
  if (!digit_suffixes_ || input.size() < 4 || input.size() > 64 ||
      input.find_first_not_of("0123456789") != string::npos ||
      !segment.HasAnyTagIn(tags_)) return exact;
  auto suffixes = New<FifoTranslation>();
  for (size_t count = 1; count <= 4 && count + 3 <= input.size(); ++count) {
    const size_t length = input.size() - count;
    Segment prefix(segment.start, segment.start + length);
    prefix.tags = segment.tags;
    auto bases = TableTranslator::Query(input.substr(0, length), prefix);
    for (size_t n = 0; bases && !bases->exhausted() && n < 16; ++n, bases->Next()) {
      auto base = As<Phrase>(Candidate::GetGenuineCandidate(bases->Peek()));
      if (!base || base->text().size() < 3 ||
          !std::all_of(base->text().begin(), base->text().end(), [](unsigned char c) {
            return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
          })) continue;
      auto entry = New<DictEntry>();
      entry->text = base->text() + input.substr(length);
      entry->custom_code = input + " ";
      entry->preedit = input;
      auto phrase = New<Phrase>(language(), "table", segment.start,
                                segment.start + input.size(), entry);
      // Inferred forms follow exact English entries. Shorter digit suffixes win
      // ties; a selected form subsequently gets normal native user-word ranking.
      phrase->set_quality(initial_quality_ - 0.25 - count * 0.01);
      suffixes->Append(phrase);
    }
  }
  if (suffixes->exhausted()) return exact;
  return New<DistinctTranslation>(exact + suffixes);
}
}  // namespace rime
#endif
