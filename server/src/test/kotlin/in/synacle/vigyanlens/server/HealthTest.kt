package `in`.synacle.vigyanlens.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthTest {
  @Test
  fun healthReturnsOk() = testApplication {
    application { module() }
    val response = client.get("/health")
    assertEquals(HttpStatusCode.OK, response.status)
    assertEquals("""{"status":"ok"}""", response.bodyAsText())
  }
}
