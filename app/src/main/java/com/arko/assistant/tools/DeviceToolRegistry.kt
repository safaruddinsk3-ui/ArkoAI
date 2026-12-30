package com.arko.assistant.tools

import android.content.Context
import com.arko.assistant.data.repository.TaskRepository
import com.arko.assistant.service.ArkoAccessibilityService
import com.arko.assistant.voice.LiveToolCall
import com.arko.assistant.voice.LiveToolDeclaration
import com.arko.assistant.voice.LiveToolResponse
import com.arko.assistant.voice.ToolParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class ToolDispatchOutcome(
    val toolName: String,
    val success: Boolean,
    val summary: String,
    val responsePayload: JsonObject
)

class DeviceToolRegistry(
    context: Context,
    private val taskRepository: TaskRepository = TaskRepository(context)
) {

    private val appContext = context.applicationContext
    private val appLauncherTool = AppLauncherTool(appContext)
    private val mapsDirectionsTool = MapsDirectionsTool(appContext)

    fun declarations(): List<LiveToolDeclaration> = listOf(
        LiveToolDeclaration(
            name = "open_app",
            description = "Resolve an installed Android app by English or Bengali common name (e.g. Facebook, TikTok, Instagram, WhatsApp, Play Store, Settings, Google Maps, YouTube) and launch it.",
            parameters = listOf(
                ToolParameterSpec(
                    name = "app_name",
                    type = "STRING",
                    description = "Common name of the app to open, e.g. 'Facebook', 'WhatsApp', 'Settings', 'ফেসবুক'."
                )
            ),
            blocking = true
        ),
        LiveToolDeclaration(
            name = "go_home",
            description = "Navigate back to the Android home screen using the Accessibility Service.",
            parameters = emptyList(),
            blocking = true
        ),
        LiveToolDeclaration(
            name = "take_screenshot",
            description = "Capture a screenshot of the current Android screen using the Accessibility Service.",
            parameters = emptyList(),
            blocking = true
        ),
        LiveToolDeclaration(
            name = "open_maps_directions",
            description = "Launch Google Maps with driving route directions between an origin and destination so the user can see the route, and return route metadata to speak a concise summary.",
            parameters = listOf(
                ToolParameterSpec(
                    name = "origin",
                    type = "STRING",
                    description = "Starting location name or 'current location' if departing from the user's current spot."
                ),
                ToolParameterSpec(
                    name = "destination",
                    type = "STRING",
                    description = "Destination address, landmark, or place name."
                )
            ),
            blocking = true
        ),
        LiveToolDeclaration(
            name = "send_whatsapp_message",
            description = "Open WhatsApp and use Accessibility Service automation to search for a contact, open their chat, type the message, and send it.",
            parameters = listOf(
                ToolParameterSpec(
                    name = "contact_name",
                    type = "STRING",
                    description = "Exact or approximate contact display name in WhatsApp."
                ),
                ToolParameterSpec(
                    name = "message",
                    type = "STRING",
                    description = "Message body text in Bengali or English to send."
                )
            ),
            blocking = true
        ),
        LiveToolDeclaration(
            name = "get_briefing",
            description = "Read pending tasks and memory reminders from the local Room database along with today's dashboard headlines so you can speak a concise morning, afternoon, or evening briefing.",
            parameters = emptyList(),
            blocking = true
        ),
        LiveToolDeclaration(
            name = "add_task",
            description = "Save a new task or reminder into the user's local Room task database.",
            parameters = listOf(
                ToolParameterSpec(
                    name = "title",
                    type = "STRING",
                    description = "Short task title or reminder description."
                ),
                ToolParameterSpec(
                    name = "due_label",
                    type = "STRING",
                    description = "Human-readable time/date label such as 'Today 7 PM' or 'Tomorrow morning'.",
                    required = false
                ),
                ToolParameterSpec(
                    name = "category",
                    type = "STRING",
                    description = "Category like 'Personal', 'Work', or 'Errands'.",
                    required = false
                ),
                ToolParameterSpec(
                    name = "priority",
                    type = "STRING",
                    description = "Priority level: 'low', 'normal', or 'high'.",
                    required = false
                )
            ),
            blocking = true
        ),
        LiveToolDeclaration(
            name = "complete_task",
            description = "Mark an existing pending task as completed by matching its title.",
            parameters = listOf(
                ToolParameterSpec(
                    name = "title_query",
                    type = "STRING",
                    description = "Part of the task title to mark completed."
                )
            ),
            blocking = true
        )
    )

    suspend fun execute(call: LiveToolCall): Pair<LiveToolResponse, ToolDispatchOutcome> {
        val outcome = when (call.name) {
            "open_app" -> handleOpenApp(call.args["app_name"].orEmpty())
            "go_home" -> handleGoHome()
            "take_screenshot" -> handleTakeScreenshot()
            "open_maps_directions" -> handleMapsDirections(
                origin = call.args["origin"].orEmpty(),
                destination = call.args["destination"].orEmpty()
            )
            "send_whatsapp_message" -> handleSendWhatsAppMessage(
                contactName = call.args["contact_name"].orEmpty(),
                message = call.args["message"].orEmpty()
            )
            "get_briefing" -> handleGetBriefing()
            "add_task" -> handleAddTask(
                title = call.args["title"].orEmpty(),
                dueLabel = call.args["due_label"].orEmpty(),
                category = call.args["category"].orEmpty(),
                priorityText = call.args["priority"].orEmpty()
            )
            "complete_task" -> handleCompleteTask(call.args["title_query"].orEmpty())
            else -> ToolDispatchOutcome(
                toolName = call.name,
                success = false,
                summary = "Unknown tool: ${call.name}",
                responsePayload = buildJsonObject {
                    put("status", "error")
                    put("error", "Tool '${call.name}' is not registered.")
                }
            )
        }

        val liveResponse = LiveToolResponse(
            id = call.id,
            name = call.name,
            response = outcome.responsePayload
        )
        return liveResponse to outcome
    }

    private suspend fun handleOpenApp(appName: String): ToolDispatchOutcome =
        withContext(Dispatchers.Main) {
            val result = appLauncherTool.openApp(appName)
            ToolDispatchOutcome(
                toolName = "open_app",
                success = result.launched,
                summary = result.message,
                responsePayload = buildJsonObject {
                    put("status", if (result.launched) "ok" else "error")
                    put("app_name", result.matchedAppName ?: appName)
                    result.packageName?.let { put("package_name", it) }
                    put("message", result.message)
                }
            )
        }

    private suspend fun handleGoHome(): ToolDispatchOutcome = withContext(Dispatchers.Main) {
        val service = ArkoAccessibilityService.currentInstance()
        if (service == null) {
            val msg = "Accessibility Service is not enabled. Ask the user to enable Arko AI Device Control in Permissions."
            return@withContext ToolDispatchOutcome(
                toolName = "go_home",
                success = false,
                summary = msg,
                responsePayload = buildJsonObject {
                    put("status", "error")
                    put("error", msg)
                }
            )
        }
        val ok = service.performGoHome()
        val msg = if (ok) "Navigated to the Android home screen." else "Failed to navigate to home screen."
        ToolDispatchOutcome(
            toolName = "go_home",
            success = ok,
            summary = msg,
            responsePayload = buildJsonObject {
                put("status", if (ok) "ok" else "error")
                put("message", msg)
            }
        )
    }

    private suspend fun handleTakeScreenshot(): ToolDispatchOutcome = withContext(Dispatchers.Main) {
        val service = ArkoAccessibilityService.currentInstance()
        if (service == null) {
            val msg = "Accessibility Service is not enabled. Ask the user to enable Arko AI Device Control in Permissions."
            return@withContext ToolDispatchOutcome(
                toolName = "take_screenshot",
                success = false,
                summary = msg,
                responsePayload = buildJsonObject {
                    put("status", "error")
                    put("error", msg)
                }
            )
        }
        val ok = service.performTakeScreenshot()
        val msg = if (ok) {
            "Screenshot captured and saved to device Screenshots."
        } else {
            "Failed to capture screenshot via Accessibility Service."
        }
        ToolDispatchOutcome(
            toolName = "take_screenshot",
            success = ok,
            summary = msg,
            responsePayload = buildJsonObject {
                put("status", if (ok) "ok" else "error")
                put("message", msg)
            }
        )
    }

    private suspend fun handleMapsDirections(
        origin: String,
        destination: String
    ): ToolDispatchOutcome = withContext(Dispatchers.Main) {
        val result = mapsDirectionsTool.openDirections(origin, destination)
        ToolDispatchOutcome(
            toolName = "open_maps_directions",
            success = result.launched,
            summary = result.message,
            responsePayload = buildJsonObject {
                put("status", if (result.launched) "ok" else "error")
                put("origin", result.originLabel)
                put("destination", result.destinationLabel)
                put("travel_mode", "driving")
                put("message", result.message)
                if (result.launched) {
                    put(
                        "spoken_summary_instruction",
                        "Confirm to the user in their spoken language that Google Maps is now showing directions from ${result.originLabel} to ${result.destinationLabel}."
                    )
                }
            }
        )
    }

    private suspend fun handleSendWhatsAppMessage(
        contactName: String,
        message: String
    ): ToolDispatchOutcome = withContext(Dispatchers.Main) {
        val service = ArkoAccessibilityService.currentInstance()
        if (service == null) {
            val msg = "Accessibility Service is disabled. Enable Arko AI Device Control in Permissions before sending WhatsApp messages."
            return@withContext ToolDispatchOutcome(
                toolName = "send_whatsapp_message",
                success = false,
                summary = msg,
                responsePayload = buildJsonObject {
                    put("status", "error")
                    put("error", msg)
                }
            )
        }

        val result = service.sendWhatsAppMessage(contactName, message)
        ToolDispatchOutcome(
            toolName = "send_whatsapp_message",
            success = result.success,
            summary = result.message,
            responsePayload = buildJsonObject {
                put("status", if (result.success) "ok" else "error")
                put("contact_name", result.contactName)
                result.packageUsed?.let { put("package", it) }
                put("message", result.message)
            }
        )
    }

    private suspend fun handleGetBriefing(): ToolDispatchOutcome = withContext(Dispatchers.IO) {
        val pendingTasks = taskRepository.getPendingTasks()
        val memoryNotes = taskRepository.getRecentMemorySummaries()
        val headlines = taskRepository.getTodayHeadlines()
        val briefing = BriefingGenerator.generate(
            pendingTasks = pendingTasks,
            memoryNotes = memoryNotes,
            headlines = headlines
        )
        ToolDispatchOutcome(
            toolName = "get_briefing",
            success = true,
            summary = "${briefing.periodEnglish}: ${briefing.pendingCount} pending task(s)",
            responsePayload = briefing.jsonPayload
        )
    }

    private suspend fun handleAddTask(
        title: String,
        dueLabel: String,
        category: String,
        priorityText: String
    ): ToolDispatchOutcome = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return@withContext ToolDispatchOutcome(
                toolName = "add_task",
                success = false,
                summary = "Task title cannot be empty.",
                responsePayload = buildJsonObject {
                    put("status", "error")
                    put("error", "Task title cannot be empty.")
                }
            )
        }
        val priority = when (priorityText.trim().lowercase()) {
            "high", "urgent" -> 2
            "low" -> 0
            else -> 1
        }
        val id = taskRepository.addTask(
            title = cleanTitle,
            dueLabel = dueLabel.ifBlank { "Today" },
            category = category.ifBlank { "General" },
            priority = priority
        )
        val summary = "Added task '$cleanTitle' (${dueLabel.ifBlank { "Today" }})."
        ToolDispatchOutcome(
            toolName = "add_task",
            success = true,
            summary = summary,
            responsePayload = buildJsonObject {
                put("status", "ok")
                put("task_id", id)
                put("title", cleanTitle)
                put("message", summary)
            }
        )
    }

    private suspend fun handleCompleteTask(titleQuery: String): ToolDispatchOutcome =
        withContext(Dispatchers.IO) {
            val completed = taskRepository.completeMatchingTask(titleQuery)
            if (completed != null) {
                val msg = "Marked '${completed.title}' as completed."
                ToolDispatchOutcome(
                    toolName = "complete_task",
                    success = true,
                    summary = msg,
                    responsePayload = buildJsonObject {
                        put("status", "ok")
                        put("title", completed.title)
                        put("message", msg)
                    }
                )
            } else {
                val msg = "No pending task matched '$titleQuery'."
                ToolDispatchOutcome(
                    toolName = "complete_task",
                    success = false,
                    summary = msg,
                    responsePayload = buildJsonObject {
                        put("status", "error")
                        put("error", msg)
                    }
                )
            }
        }
}
