package com.ninja.code.data

import org.json.JSONArray
import org.json.JSONObject

object ToolDefinitions {
    fun create(): JSONArray {
        val tools = JSONArray()
        tools.put(function(
            "list_files",
            "List files and folders inside the selected workspace. Use a relative path; use an empty path for the workspace root.",
            JSONObject()
                .put("path", stringField("Relative folder path", required = false))
        ))
        tools.put(function(
            "read_file",
            "Read a UTF-8 text file inside the selected workspace. The path must be relative to the workspace root.",
            JSONObject()
                .put("path", stringField("Relative file path", required = true))
        ))
        tools.put(function(
            "search_files",
            "Search for a plain-text phrase inside readable workspace files. Returns matching file names and line snippets.",
            JSONObject()
                .put("query", stringField("Text to search for", required = true))
                .put("path", stringField("Optional relative folder", required = false))
        ))
        tools.put(function(
            "write_file",
            "Create or replace a UTF-8 text file in the workspace. The app will ask the user for approval before writing anything.",
            JSONObject()
                .put("path", stringField("Relative file path", required = true))
                .put("content", stringField("Complete new file content", required = true))
        ))
        return tools
    }

    private fun function(name: String, description: String, properties: JSONObject): JSONObject {
        val parameters = JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put("additionalProperties", false)
        val required = JSONArray()
        properties.keys().forEach { key ->
            if (properties.getJSONObject(key).optBoolean("_required")) required.put(key)
        }
        properties.keys().forEach { key ->
            properties.getJSONObject(key).remove("_required")
        }
        parameters.put("required", required)
        return JSONObject()
            .put("type", "function")
            .put("function", JSONObject()
                .put("name", name)
                .put("description", description)
                .put("parameters", parameters))
    }

    private fun stringField(description: String, required: Boolean): JSONObject = JSONObject()
        .put("type", "string")
        .put("description", description)
        .put("_required", required)
}
