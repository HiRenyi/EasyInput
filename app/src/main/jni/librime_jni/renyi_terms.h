#pragma once

#include <array>
#include <string>
#include <string_view>

namespace renyi {

// Lowercase keys, longest first where one term is a prefix of another.
inline constexpr std::string_view kTerms[] = {
    "wireguard", "openssh", "tailscale", "github", "docker", "linux",
    "https", "http", "ssh", "key", "vpn", "dns", "tcp", "udp", "api", "git",
};

inline constexpr std::string_view kDisplayTerms[] = {
    "WireGuard", "OpenSSH", "Tailscale", "GitHub", "Docker", "Linux",
    "HTTPS", "HTTP", "SSH", "key", "VPN", "DNS", "TCP", "UDP", "API", "git",
};

// The caller supplies lowercase ASCII. A partial match must not take over a pinyin sentence.
inline std::string LiteralTerms(std::string_view raw, std::string_view lower) {
  if (raw.size() != lower.size()) return {};
  std::string result;
  while (!lower.empty()) {
    size_t length = 0;
    for (const auto term : kTerms) {
      if (lower.substr(0, term.size()) == term) {
        length = term.size();
        break;
      }
    }
    if (!length) return {};
    if (!result.empty()) result += ' ';
    result.append(raw.data(), length);
    lower.remove_prefix(length);
    raw.remove_prefix(length);
  }
  return result;
}

// Match a single technical term on a merged-key layout (e.g. 14-key):
// - If the user explicitly swiped at least one exact lowercase letter (other than single-letter keys l/m),
//   allow any technical term (>= 3 letters) matching every key.
// - If all keys are merged taps, only match distinctive longer terms (>= 5 letters) so short Chinese codes
//   are never hijacked.
inline std::string MatchMergedTerm(std::string_view input, const std::array<std::string, 128>& letters) {
  if (input.size() < 3) return {};
  bool has_exact_swipe = false;
  for (char c : input) {
    if (c >= 'a' && c <= 'z' && c != 'l' && c != 'm') {
      has_exact_swipe = true;
      break;
    }
  }
  const size_t min_len = has_exact_swipe ? 3 : 5;
  if (input.size() < min_len) return {};
  for (size_t idx = 0; idx < sizeof(kTerms) / sizeof(kTerms[0]); ++idx) {
    const auto term = kTerms[idx];
    if (term.size() != input.size()) continue;
    bool ok = true;
    for (size_t i = 0; i < term.size(); ++i) {
      const unsigned char key = static_cast<unsigned char>(input[i]);
      if (key >= 128 || letters[key].find(term[i]) == std::string::npos) {
        ok = false;
        break;
      }
    }
    if (ok) return std::string(kDisplayTerms[idx]);
  }
  return {};
}

}  // namespace renyi
