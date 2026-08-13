package com.codeoxy.kicktv.data.categories

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.CategoryDto
import javax.inject.Inject

data class Category(
    val slug: String,
    val name: String,
    val coverUrl: String?,
    val totalViewers: Int,
)

class CategoriesRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Throws on failure — categories are a primary screen, so the ViewModel
     * maps the exception to UiState.Error and the screen shows a retry UI.
     */
    suspend fun getCategories(): List<Category> =
        webApi.getCategories().mapNotNull { it.toDomain() }

    suspend fun getCategory(slug: String): Category? = try {
        webApi.getCategory(slug).toDomain()
    } catch (e: Exception) {
        Log.w("CategoriesRepository", "Failed to load category $slug", e)
        null
    }
}

// A category without a slug can't be opened — drop it instead of crashing.
private fun CategoryDto.toDomain(): Category? {
    val slug = slug ?: return null
    return Category(
        slug = slug,
        name = name.ifEmpty { slug },
        coverUrl = banner?.url ?: icon,
        totalViewers = viewers,
    )
}
