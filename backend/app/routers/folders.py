from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy.orm import Session
from sqlalchemy import select, update, delete, func
from sqlalchemy.exc import IntegrityError

from app import schemas
from app.auth import current_profile
from app.database import get_db

from app.models import Folder, Profile, Todo



router = APIRouter(prefix="/folders", tags=["folders"])


def get_folder_or_404(db: Session, profile: Profile, folder_id: int) -> Folder:
    """Ordner nur, wenn er zum Profil gehört (fremde Ordner sehen aus wie nicht vorhanden)."""
    folder = db.scalar(select(Folder).where(Folder.id == folder_id, Folder.profile_id == profile.id))
    if folder is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Folder not found")
    return folder


@router.get("", response_model=list[schemas.FolderRead])
def list_folders(db: Session = Depends(get_db), profile: Profile = Depends(current_profile)):
    """Alle Ordner des Profils, sortiert nach `position`."""
    db_folders = db.execute(
        select(Folder).where(Folder.profile_id == profile.id).order_by(Folder.position)
    ).scalars().all()
    if not db_folders:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="No folders found")
    return db_folders
    


@router.post("", response_model=schemas.FolderRead, status_code=status.HTTP_201_CREATED)
def create_folder(
    data: schemas.FolderCreate,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Ordner anlegen."""
    max_position = db.scalar(select(func.max(Folder.position)).where(Folder.profile_id == profile.id))
    if max_position is None:
        position = 0
    else:
        position = max_position + 1
    folder = Folder(
        profile_id=profile.id,
        name=data.name,
        color_family=data.color_family,
        color_shade=data.color_shade,
        position=position,
    )
    db.add(folder)
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Folder name already exists")
    db.refresh(folder)
    return folder


@router.put("/order", response_model=list[schemas.FolderRead])
def reorder_folders(
    data: schemas.FolderOrder,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Reihenfolge setzen: `position` = Index in `folder_ids`, in einer Transaktion. Die Liste muss
    genau alle Ordner des Profils enthalten (jeden einmal), sonst 422. Antwort wie `GET /folders`."""
    folders = db.scalars(select(Folder).where(Folder.profile_id == profile.id)).all()
    if len(data.folder_ids) != len(set(data.folder_ids)) or set(data.folder_ids) != {f.id for f in folders}:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="folder_ids must contain every folder of the profile exactly once",
        )
    by_id = {f.id: f for f in folders}
    for index, folder_id in enumerate(data.folder_ids):
        by_id[folder_id].position = index
    db.commit()
    return sorted(folders, key=lambda f: f.position)


@router.patch("/{folder_id}", response_model=schemas.FolderRead)
def update_folder(
    folder_id: int,
    data: schemas.FolderUpdate,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Name, Farbe oder Position ändern."""
    folder = get_folder_or_404(db, profile, folder_id)

    for field, value in data.model_dump(exclude_unset=True).items():
        setattr(folder, field, value)

    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Folder name already exists")
    db.refresh(folder)
    return folder


@router.delete("/{folder_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_folder(
    folder_id: int,
    todos: Literal["move", "delete"] = "move",
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Ordner löschen. 409 bei "Allgemein" (is_system). `todos` bestimmt, was mit seinen
    Todos passiert (auch ausgeblendete erledigte): `move` (Standard) verschiebt sie nach
    Allgemein, `delete` löscht sie mit."""
    folder = get_folder_or_404(db, profile, folder_id)
    if folder.is_system:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="System folder cannot be deleted")

    if todos == "delete":
        db.execute(delete(Todo).where(Todo.folder_id == folder_id))
    else:
        general = db.scalar(
            select(Folder).where(Folder.is_system, Folder.profile_id == profile.id)
        )
        db.execute(update(Todo).where(Todo.folder_id == folder_id).values(folder_id=general.id))
    db.delete(folder)
    db.commit()