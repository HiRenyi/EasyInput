#pragma once

#include <string>
#include <string_view>

namespace renyi {

// Lowercase keys, longest first where one term is a prefix of another.
inline constexpr std::string_view kTerms[] = {
    "wireguard", "openssh", "tailscale", "github", "docker", "linux",
    "https", "http", "ssh", "key", "vpn", "dns", "tcp", "udp", "api",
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

}  // namespace renyi
