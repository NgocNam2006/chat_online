    suspend fun updateDisplayNameOnline(user: UserAccount, newDisplayName: String): Result<UserAccount> {
        val cleanName = newDisplayName.trim()
        if (cleanName.length < 2) {
            return Result.failure(Exception("Tên hiển thị tối thiểu 2 ký tự"))
        }
        return try {
            if (user.role != UserRole.GUEST) {
                db?.collection("users")?.document(user.id)
                    ?.update("displayName", cleanName)?.await()
            }
            val updated = user.copy(displayName = cleanName)
            setCurrentSession(updated)
            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể đổi tên hiển thị"))
        }
    }

    suspend fun changePasswordOnline(currentPassword: String, newPassword: String): Result<Unit> {
        val firebaseUser = auth?.currentUser
            ?: return Result.failure(Exception("Không tìm thấy phiên đăng nhập"))
        val email = firebaseUser.email
            ?: return Result.failure(Exception("Tài khoản Guest không hỗ trợ đổi mật khẩu"))
        if (currentPassword.isEmpty()) {
            return Result.failure(Exception("Vui lòng nhập mật khẩu hiện tại"))
        }
        if (newPassword.length < 6) {
            return Result.failure(Exception("Mật khẩu mới yêu cầu tối thiểu 6 ký tự"))
        }
        return try {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            firebaseUser.reauthenticate(credential).await()
            firebaseUser.updatePassword(newPassword).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception("Mật khẩu hiện tại không đúng hoặc lỗi xác thực: ${e.localizedMessage}"))
        }
    }
