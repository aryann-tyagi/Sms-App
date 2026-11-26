package dev.localsms

data class SendProgress(val completed: Set<String>, val finished: Boolean, val failed: Boolean) {
    companion object {
        fun record(completed: Set<String>, part: Int, count: Int, success: Boolean): SendProgress {
            require(count > 0 && part in 0 until count)
            val updated = completed + part.toString()
            return SendProgress(updated, !success || updated.size == count, !success)
        }
    }
}
