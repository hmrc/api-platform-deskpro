/*
 * Copyright 2024 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package uk.gov.hmrc.apiplatformdeskpro.scheduled

import java.time.ZoneOffset
import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future

import uk.gov.hmrc.apiplatformdeskpro.config.AppConfig
import uk.gov.hmrc.apiplatformdeskpro.connector.{DeskproConnector, DeveloperConnector}
import uk.gov.hmrc.apiplatformdeskpro.domain.models.connector.RegisteredUser
import uk.gov.hmrc.apiplatformdeskpro.domain.models.mongo.MigratedUser
import uk.gov.hmrc.apiplatformdeskpro.domain.models.{DeskproPersonCreationFailure, DeskproPersonCreationSuccess, DeskproPersonExistsInDeskpro}
import uk.gov.hmrc.apiplatformdeskpro.repository.MigratedUserRepository
import uk.gov.hmrc.apiplatformdeskpro.utils.AsyncHmrcSpec
import uk.gov.hmrc.http.HeaderCarrier

import uk.gov.hmrc.apiplatform.modules.common.domain.models.{LaxEmailAddress, UserId}
import uk.gov.hmrc.apiplatform.modules.common.utils.FixedClock

class CreatePersonServiceSpec extends AsyncHmrcSpec with FixedClock {

  trait Setup {
    implicit val hc: HeaderCarrier = HeaderCarrier()

    val mockDeskproConnector: DeskproConnector            = mock[DeskproConnector]
    val mockDeveloperConnector: DeveloperConnector        = mock[DeveloperConnector]
    val mockMigrateUserRepository: MigratedUserRepository = mock[MigratedUserRepository]
    val mockAppConfig: AppConfig                          = mock[AppConfig]

    val firstName1 = "Bob"
    val lastName1  = "Holness"
    val email1     = "bob@exmaple.com"

    val firstName2 = "John"
    val lastName2  = "Doe"
    val email2     = "jb@exmaple.com"

    val user1 = RegisteredUser(LaxEmailAddress(email1), UserId.random, firstName1, lastName1)
    val user2 = RegisteredUser(LaxEmailAddress(email2), UserId.random, firstName2, lastName2)

    when(mockAppConfig.deskproBatchSize).thenReturn(1)
    when(mockAppConfig.deskproBatchPause).thenReturn(1000)

    val underTest = new CreatePersonService(mockMigrateUserRepository, mockDeskproConnector, mockDeveloperConnector, mockAppConfig, clock)

    val getUsersResponse = List(user1, user2)
  }

  "CreatePersonService" should {
    "successfully create users when users are returned from developerConnector" in new Setup {
      when(mockDeveloperConnector.searchDevelopers(*[Some[Int]])(using *)).thenReturn(Future.successful(getUsersResponse))
      when(mockDeskproConnector.createPerson(*[UserId], *, *)(using *)).thenReturn(Future.successful(DeskproPersonCreationSuccess))
      when(mockMigrateUserRepository.userExists(*[UserId])).thenReturn(Future.successful(false))
      when(mockMigrateUserRepository.saveMigratedUser(*)).thenReturn(Future.successful(()))

      val result = await(underTest.pushNewUsersToDeskpro())
      result shouldBe ()
      verify(mockDeskproConnector).createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)
      verify(mockDeskproConnector).createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)
    }

    "request only daysToLookBackInNormalRun users if not in the initial import" in new Setup {
      when(mockAppConfig.initialImport).thenReturn(false)
      when(mockDeveloperConnector.searchDevelopers(*[Some[Int]])(using *)).thenReturn(Future.successful(getUsersResponse))
      when(mockDeskproConnector.createPerson(*[UserId], *, *)(using *)).thenReturn(Future.successful(DeskproPersonCreationSuccess))
      when(mockMigrateUserRepository.userExists(*[UserId])).thenReturn(Future.successful(false))
      when(mockMigrateUserRepository.saveMigratedUser(*)).thenReturn(Future.successful(()))

      val result = await(underTest.pushNewUsersToDeskpro())
      result shouldBe ()
      verify(mockDeveloperConnector).searchDevelopers(eqTo(Some(underTest.daysToLookBackInNormalRun)))(using *)
      verify(mockDeskproConnector).createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)
      verify(mockDeskproConnector).createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)
    }

    "request all users if in the initial import" in new Setup {
      when(mockAppConfig.initialImport).thenReturn(true)
      when(mockDeveloperConnector.searchDevelopers(*[Some[Int]])(using *)).thenReturn(Future.successful(getUsersResponse))
      when(mockDeskproConnector.createPerson(*[UserId], *, *)(using *)).thenReturn(Future.successful(DeskproPersonCreationSuccess))
      when(mockMigrateUserRepository.userExists(*[UserId])).thenReturn(Future.successful(false))
      when(mockMigrateUserRepository.saveMigratedUser(*)).thenReturn(Future.successful(()))

      val result = await(underTest.pushNewUsersToDeskpro())
      result shouldBe ()
      verify(mockDeveloperConnector).searchDevelopers(eqTo(None))(using *)
      verify(mockDeskproConnector).createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)
      verify(mockDeskproConnector).createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)
    }

    "successfully processes all users when 1st create fails" in new Setup {
      when(mockDeveloperConnector.searchDevelopers(*[Some[Int]])(using *)).thenReturn(Future.successful(getUsersResponse))
      when(mockDeskproConnector.createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)).thenReturn(Future.successful(DeskproPersonCreationFailure))
      when(mockDeskproConnector.createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)).thenReturn(Future.successful(DeskproPersonCreationSuccess))
      when(mockMigrateUserRepository.saveMigratedUser(*)).thenReturn(Future.successful(()))
      when(mockMigrateUserRepository.userExists(*[UserId])).thenReturn(Future.successful(false))

      val result = await(underTest.pushNewUsersToDeskpro())
      result shouldBe ()
      verify(mockDeskproConnector).createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)
      verify(mockDeskproConnector).createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)
    }

    "skip user if user already in migrated users db" in new Setup {
      when(mockDeveloperConnector.searchDevelopers(*[Some[Int]])(using *)).thenReturn(Future.successful(getUsersResponse))
      when(mockDeskproConnector.createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)).thenReturn(Future.successful(DeskproPersonCreationSuccess))
      when(mockMigrateUserRepository.saveMigratedUser(*)).thenReturn(Future.successful(()))
      when(mockMigrateUserRepository.userExists(eqTo(user1.userId))).thenReturn(Future.successful(true))
      when(mockMigrateUserRepository.userExists(eqTo(user2.userId))).thenReturn(Future.successful(false))

      val result = await(underTest.pushNewUsersToDeskpro())
      result shouldBe ()
      verify(mockDeskproConnector, times(0)).createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)
      verify(mockDeskproConnector, times(1)).createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)
    }

    "if user1 migrated but user2 allready in deskpro, ensure user 2 is saved in db" in new Setup {
      when(mockDeveloperConnector.searchDevelopers(*[Some[Int]])(using *)).thenReturn(Future.successful(getUsersResponse))
      when(mockDeskproConnector.createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)).thenReturn(Future.successful(DeskproPersonCreationSuccess))
      when(mockDeskproConnector.createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)).thenReturn(Future.successful(DeskproPersonExistsInDeskpro))
      when(mockMigrateUserRepository.saveMigratedUser(eqTo(MigratedUser(user2.email, user2.userId, now.toInstant(ZoneOffset.UTC))))).thenReturn(Future.successful(()))
      when(mockMigrateUserRepository.userExists(eqTo(user1.userId))).thenReturn(Future.successful(true))
      when(mockMigrateUserRepository.userExists(eqTo(user2.userId))).thenReturn(Future.successful(false))

      val result = await(underTest.pushNewUsersToDeskpro())

      result shouldBe ()
      verify(mockDeskproConnector, times(0)).createPerson(eqTo(user1.userId), eqTo(s"$firstName1 $lastName1"), eqTo(email1))(using *)
      verify(mockDeskproConnector, times(1)).createPerson(eqTo(user2.userId), eqTo(s"$firstName2 $lastName2"), eqTo(email2))(using *)
      verify(mockMigrateUserRepository).saveMigratedUser(eqTo(MigratedUser(user2.email, user2.userId, now.toInstant(ZoneOffset.UTC))))
    }
  }
}
