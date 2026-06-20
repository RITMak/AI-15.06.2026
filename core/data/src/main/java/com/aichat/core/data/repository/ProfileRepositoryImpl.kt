package com.aichat.core.data.repository

import com.aichat.core.database.dao.ProfileDao
import com.aichat.core.data.mapper.toDomain
import com.aichat.core.data.mapper.toEntity
import com.aichat.core.domain.model.ProfileDomain
import com.aichat.core.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao
) : ProfileRepository {

    override suspend fun createProfile(name: String): ProfileDomain {
        profileDao.setAllInactive()
        val profile = ProfileDomain(
            id = UUID.randomUUID().toString(),
            name = name,
            isActive = true
        )
        profileDao.upsert(profile.toEntity())
        return profile
    }

    override suspend fun deleteProfile(profileId: String) {
        profileDao.delete(profileId)
    }

    override suspend fun setActiveProfile(profileId: String) {
        profileDao.setAllInactive()
        val profile = profileDao.getProfileById(profileId) ?: return
        profileDao.upsert(profile.copy(isActive = true))
    }

    override fun getActiveProfile(): Flow<ProfileDomain?> {
        return profileDao.getActiveProfile().map { it?.toDomain() }
    }

    override fun getAllProfiles(): Flow<List<ProfileDomain>> {
        return profileDao.getAllProfiles().map { entities -> entities.map { it.toDomain() } }
    }
}