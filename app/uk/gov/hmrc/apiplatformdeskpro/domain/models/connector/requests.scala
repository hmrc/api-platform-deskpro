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

package uk.gov.hmrc.apiplatformdeskpro.domain.models.connector

import scala.util.Properties

import play.api.libs.json.JsonConfiguration.Aux
import play.api.libs.json.JsonNaming.SnakeCase
import play.api.libs.json.{Format, Json, JsonConfiguration, OFormat}

import uk.gov.hmrc.apiplatform.modules.common.domain.services.SimpleEnumJsonFormatting

sealed trait QueryPersonRequest

case class GetOrganisationByPersonEmailRequest(
    primaryEmail: String,
    include: String = "organization_member,organization"
  )

object GetOrganisationByPersonEmailRequest extends QueryPersonRequest {
  implicit val config: Aux[Json.MacroOptions]        = JsonConfiguration(SnakeCase)
  given OFormat[GetOrganisationByPersonEmailRequest] = Json.format[GetOrganisationByPersonEmailRequest]
}

case class GetPersonByEmailRequest(
    primaryEmail: String
  )

object GetPersonByEmailRequest extends QueryPersonRequest {
  implicit val config: Aux[Json.MacroOptions] = JsonConfiguration(SnakeCase)
  given OFormat[GetPersonByEmailRequest]      = Json.format[GetPersonByEmailRequest]
}

case class UpdateTicketStatusRequest(
    status: String
  )

object UpdateTicketStatusRequest {
  given Format[UpdateTicketStatusRequest] = Json.format[UpdateTicketStatusRequest]
}

case class CreateResponseRequest(
    person: String,
    message: String
  )

object CreateResponseRequest {
  def fromRaw(person: String, message: String): CreateResponseRequest = CreateResponseRequest(person, message.replaceAll(Properties.lineSeparator, "<br>"))

  given Format[CreateResponseRequest] = Json.format[CreateResponseRequest]
}

case class AttachmentRequest(
    blob_auth: String
  )

object AttachmentRequest {
  def fromRaw(blobAuth: String): AttachmentRequest = AttachmentRequest(blobAuth)

  given Format[AttachmentRequest] = Json.format[AttachmentRequest]
}

case class CreateMessageRequest(
    message: String,
    person: String,
    attachments: Map[String, AttachmentRequest]
  )

object CreateMessageRequest {

  def fromRaw(message: String, person: String, attachments: Map[String, AttachmentRequest]): CreateMessageRequest =
    CreateMessageRequest(message.replaceAll(Properties.lineSeparator, "<br>"), person, attachments)

  given Format[CreateMessageRequest] = Json.format[CreateMessageRequest]
}

case class UpdateMessageRequest(
    message: String,
    attachments: Map[String, AttachmentRequest]
  )

object UpdateMessageRequest {
  given Format[UpdateMessageRequest] = Json.format[UpdateMessageRequest]
}

enum TicketStatus(val value: String) {
  case AwaitingAgent extends TicketStatus("awaiting_agent")
  case Resolved      extends TicketStatus("resolved")

  override def toString: String = value
}

object TicketStatus {
  def apply(text: String): Option[TicketStatus] = TicketStatus.values.find(_.value == text)

  given Format[TicketStatus] = SimpleEnumJsonFormatting.createStringFormatFor[TicketStatus]("Ticket Status", apply(_))
}

/*
 * Batch requests
 */

case class BatchRequestDetails(
    url: String,
    method: String = "GET",
    payload: Option[String] = None
  )

object BatchRequestDetails {
  given OFormat[BatchRequestDetails] = Json.format[BatchRequestDetails]
}

sealed trait BatchDetails

case class BatchTicketRequest(
    ticket: BatchRequestDetails,
    messages: BatchRequestDetails,
    attachments: BatchRequestDetails
  )

object BatchTicketRequest extends BatchDetails {
  given OFormat[BatchTicketRequest] = Json.format[BatchTicketRequest]
}

case class BatchRequest(
    requests: BatchTicketRequest
  )

object BatchRequest {
  given OFormat[BatchRequest] = Json.format[BatchRequest]
}
