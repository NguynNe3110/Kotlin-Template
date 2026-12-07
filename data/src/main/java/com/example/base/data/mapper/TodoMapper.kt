package com.example.base.data.mapper

import com.example.base.data.model.TodoDto
import com.example.base.domain.model.Todo

object TodoMapper : BiMapper<TodoDto, Todo> {
    override fun toDomain(dto: TodoDto): Todo = Todo(
        id = dto.id,
        title = dto.title,
        isCompleted = dto.isCompleted
    )

    override fun toDto(domain: Todo): TodoDto = TodoDto(
        id = domain.id,
        title = domain.title,
        isCompleted = domain.isCompleted
    )
}
