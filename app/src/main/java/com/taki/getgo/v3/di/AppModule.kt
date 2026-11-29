package com.taki.getgo.v3.di

import android.content.Context
import androidx.room.Room
import com.taki.getgo.v3.data.local.DownloadDao
import com.taki.getgo.v3.data.local.GetGoDatabase
import com.taki.getgo.v3.data.local.MetadataDao
import com.taki.getgo.v3.data.local.PlaylistDao
import com.taki.getgo.v3.data.repository.DownloadRepositoryImpl
import com.taki.getgo.v3.data.repository.MetadataRepository
import com.taki.getgo.v3.data.repository.PlaylistRepositoryImpl
import com.taki.getgo.v3.domain.repository.DownloadRepository
import com.taki.getgo.v3.domain.repository.PlaylistRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * v3 dependency graph (Hilt). One Room database, one repository
 * instance each — the ViewModel and the foreground service share
 * the same queue through them.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GetGoDatabase =
        Room.databaseBuilder(context, GetGoDatabase::class.java, GetGoDatabase.NAME)
            // Beta: the schema is still moving (v2 adds the format
            // option columns). Dropping the tables on a bump is
            // acceptable while no public release exists; replace
            // with real migrations before any public release.
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideDownloadDao(db: GetGoDatabase): DownloadDao = db.downloadDao()

    @Provides
    fun providePlaylistDao(db: GetGoDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideMetadataDao(db: GetGoDatabase): MetadataDao = db.metadataDao()

    @Provides
    @Singleton
    fun provideDownloadRepository(impl: DownloadRepositoryImpl): DownloadRepository = impl

    @Provides
    @Singleton
    fun providePlaylistRepository(impl: PlaylistRepositoryImpl): PlaylistRepository = impl

    @Provides
    @Singleton
    fun provideMetadataRepository(dao: MetadataDao): MetadataRepository =
        MetadataRepository(dao)
}
