package `in`.synacle.vigyanlens.core.common.api

/**
 * Errors are values (MASTER.md "Code rules"): nothing throws across a module boundary. Every
 * public suspend/async API returns an [Outcome] or a sealed state of its own.
 */
sealed interface Outcome<out T> {
  data class Ok<out T>(val value: T) : Outcome<T>

  data class Err(val error: AppError) : Outcome<Nothing>

  val isOk: Boolean
    get() = this is Ok

  fun getOrNull(): T? = (this as? Ok)?.value

  fun errorOrNull(): AppError? = (this as? Err)?.error

  companion object {
    val Unit: Outcome<kotlin.Unit> = Ok(kotlin.Unit)
  }
}

inline fun <T, R> Outcome<T>.map(transform: (T) -> R): Outcome<R> =
  when (this) {
    is Outcome.Ok -> Outcome.Ok(transform(value))
    is Outcome.Err -> this
  }

inline fun <T> Outcome<T>.onOk(block: (T) -> Unit): Outcome<T> {
  if (this is Outcome.Ok) block(value)
  return this
}

inline fun <T> Outcome<T>.onErr(block: (AppError) -> Unit): Outcome<T> {
  if (this is Outcome.Err) block(error)
  return this
}

/** Why something failed, in a form callers can branch on (to pick a fallback). */
sealed interface AppError {
  val message: String

  /** The call took longer than its budget (e.g. 8 s text, 12 s vision). */
  data class Timeout(override val message: String = "timed out") : AppError

  /** No network, or the server is unreachable. */
  data class Offline(override val message: String = "offline") : AppError

  /** A capability is missing on this device (no sensor, no ARCore, model not downloaded...). */
  data class Unavailable(override val message: String) : AppError

  /** Input or output failed validation (bad spec, invalid JSON, out-of-range value). */
  data class Invalid(override val message: String) : AppError

  /** A required permission (camera, mic) was not granted. */
  data class PermissionDenied(val permission: String) : AppError {
    override val message: String
      get() = "permission denied: $permission"
  }

  /** Stopped by the caller or superseded by a newer request. */
  data class Cancelled(override val message: String = "cancelled") : AppError

  /** Anything else; [cause] is kept for logs only. */
  data class Unknown(override val message: String, val cause: Throwable? = null) : AppError
}
