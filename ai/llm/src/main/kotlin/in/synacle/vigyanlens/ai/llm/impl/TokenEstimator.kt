package `in`.synacle.vigyanlens.ai.llm.impl

import kotlin.math.ceil

/**
 * Conservative token estimate without loading a tokenizer. English text averages about 4 chars
 * per token on Gemma/Qwen tokenizers; we use 3.5 to err high. Non-ASCII text (symbols, other scripts)
 * often take one token per character or more, so each non-ASCII char counts as one token.
 * Over-estimating only means we trim snippets a little early, which is the safe direction.
 */
internal object TokenEstimator {
  fun estimate(text: String): Int {
    var ascii = 0
    var other = 0
    for (c in text) if (c.code < 128) ascii++ else other++
    return ceil(ascii / 3.5).toInt() + other
  }
}
