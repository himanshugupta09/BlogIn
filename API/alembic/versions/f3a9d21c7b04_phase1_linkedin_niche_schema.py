"""phase1 linkedin niche schema

Revision ID: f3a9d21c7b04
Revises: 232931dfaa07
Create Date: 2026-12-13 00:45:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


revision: str = 'f3a9d21c7b04'
down_revision: Union[str, Sequence[str], None] = '232931dfaa07'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    bind = op.get_bind()
    is_postgres = bind.dialect.name == 'postgresql'

    # followers upgrades
    op.add_column(
        'followers',
        sa.Column('kind', sa.String(length=20), server_default='follow', nullable=False),
    )
    op.add_column('followers', sa.Column('note', sa.String(length=280), nullable=True))

    # users upgrades
    op.add_column('users', sa.Column('headline', sa.String(length=160), nullable=True))
    op.add_column('users', sa.Column('location', sa.String(length=80), nullable=True))
    op.add_column('users', sa.Column('open_to', sa.String(length=40), nullable=True))
    op.add_column('users', sa.Column('website_url', sa.String(length=300), nullable=True))
    op.add_column('users', sa.Column('github_url', sa.String(length=300), nullable=True))
    op.add_column('users', sa.Column('linkedin_url', sa.String(length=300), nullable=True))
    op.add_column('users', sa.Column('skills', sa.JSON(), nullable=True))
    op.add_column(
        'users',
        sa.Column('is_verified', sa.Boolean(), server_default=sa.false(), nullable=False),
    )
    op.add_column('users', sa.Column('last_active_at', sa.DateTime(timezone=True), nullable=True))

    # posts upgrades
    if is_postgres:
        op.alter_column(
            'posts',
            'title',
            existing_type=sa.String(length=100),
            type_=sa.String(length=160),
            nullable=False,
        )
        op.alter_column(
            'posts',
            'content',
            existing_type=sa.JSON(),
            type_=sa.Text(),
            postgresql_using='content::text',
            nullable=False,
        )
    else:
        with op.batch_alter_table('posts') as batch_op:
            batch_op.alter_column(
                'title',
                existing_type=sa.String(length=100),
                type_=sa.String(length=160),
                nullable=False,
            )
            batch_op.alter_column(
                'content',
                existing_type=sa.JSON(),
                type_=sa.Text(),
                nullable=False,
            )

    op.add_column(
        'posts',
        sa.Column('post_type', sa.String(length=32), server_default='insight', nullable=False),
    )
    op.add_column(
        'posts',
        sa.Column('visibility', sa.String(length=20), server_default='public', nullable=False),
    )
    op.add_column(
        'posts',
        sa.Column('comments_count', sa.Integer(), server_default='0', nullable=False),
    )
    op.add_column(
        'posts',
        sa.Column('bookmarks_count', sa.Integer(), server_default='0', nullable=False),
    )
    op.add_column(
        'posts',
        sa.Column('reposts_count', sa.Integer(), server_default='0', nullable=False),
    )
    op.add_column('posts', sa.Column('repost_of_id', sa.Integer(), nullable=True))
    op.create_index(op.f('ix_posts_post_type'), 'posts', ['post_type'], unique=False)
    if is_postgres:
        op.create_foreign_key(
            'fk_posts_repost_of_id',
            'posts',
            'posts',
            ['repost_of_id'],
            ['id'],
            ondelete='SET NULL',
        )

    # comments upgrades
    op.add_column('comments', sa.Column('parent_id', sa.Integer(), nullable=True))
    op.create_index(op.f('ix_comments_parent_id'), 'comments', ['parent_id'], unique=False)
    if is_postgres:
        op.create_foreign_key(
            'fk_comments_parent_id',
            'comments',
            'comments',
            ['parent_id'],
            ['id'],
            ondelete='CASCADE',
        )

    # notifications upgrades
    op.add_column('notifications', sa.Column('entity_id', sa.Integer(), nullable=True))
    op.create_index(
        op.f('ix_notifications_recipient_id'), 'notifications', ['recipient_id'], unique=False
    )

    # new tables
    op.create_table(
        'user_projects',
        sa.Column('id', sa.Integer(), nullable=False),
        sa.Column('user_id', sa.Integer(), nullable=False),
        sa.Column('title', sa.String(length=120), nullable=False),
        sa.Column('summary', sa.Text(), nullable=False),
        sa.Column('tech_tags', sa.JSON(), nullable=True),
        sa.Column('link_url', sa.String(length=300), nullable=True),
        sa.Column('created_at', sa.DateTime(timezone=True), nullable=True),
        sa.ForeignKeyConstraint(['user_id'], ['users.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('id'),
    )
    op.create_index(op.f('ix_user_projects_id'), 'user_projects', ['id'], unique=False)
    op.create_index(op.f('ix_user_projects_user_id'), 'user_projects', ['user_id'], unique=False)

    op.create_table(
        'bookmarks',
        sa.Column('user_id', sa.Integer(), nullable=False),
        sa.Column('post_id', sa.Integer(), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), nullable=True),
        sa.ForeignKeyConstraint(['post_id'], ['posts.id'], ondelete='CASCADE'),
        sa.ForeignKeyConstraint(['user_id'], ['users.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('user_id', 'post_id'),
    )

    op.create_table(
        'user_blocks',
        sa.Column('blocker_id', sa.Integer(), nullable=False),
        sa.Column('blocked_id', sa.Integer(), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), nullable=True),
        sa.ForeignKeyConstraint(['blocked_id'], ['users.id'], ondelete='CASCADE'),
        sa.ForeignKeyConstraint(['blocker_id'], ['users.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('blocker_id', 'blocked_id'),
    )

    op.create_table(
        'device_tokens',
        sa.Column('id', sa.Integer(), nullable=False),
        sa.Column('user_id', sa.Integer(), nullable=False),
        sa.Column('token', sa.String(length=512), nullable=False),
        sa.Column('platform', sa.String(length=20), nullable=False),
        sa.Column('updated_at', sa.DateTime(timezone=True), nullable=True),
        sa.ForeignKeyConstraint(['user_id'], ['users.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('id'),
        sa.UniqueConstraint('token'),
    )
    op.create_index(op.f('ix_device_tokens_id'), 'device_tokens', ['id'], unique=False)
    op.create_index(op.f('ix_device_tokens_user_id'), 'device_tokens', ['user_id'], unique=False)

    op.create_table(
        'reports',
        sa.Column('id', sa.Integer(), nullable=False),
        sa.Column('reporter_id', sa.Integer(), nullable=False),
        sa.Column('target_type', sa.String(length=20), nullable=False),
        sa.Column('target_id', sa.Integer(), nullable=False),
        sa.Column('reason', sa.String(length=300), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), nullable=True),
        sa.ForeignKeyConstraint(['reporter_id'], ['users.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('id'),
    )
    op.create_index(op.f('ix_reports_id'), 'reports', ['id'], unique=False)


def downgrade() -> None:
    bind = op.get_bind()
    is_postgres = bind.dialect.name == 'postgresql'

    op.drop_index(op.f('ix_reports_id'), table_name='reports')
    op.drop_table('reports')
    op.drop_index(op.f('ix_device_tokens_user_id'), table_name='device_tokens')
    op.drop_index(op.f('ix_device_tokens_id'), table_name='device_tokens')
    op.drop_table('device_tokens')
    op.drop_table('user_blocks')
    op.drop_table('bookmarks')
    op.drop_index(op.f('ix_user_projects_user_id'), table_name='user_projects')
    op.drop_index(op.f('ix_user_projects_id'), table_name='user_projects')
    op.drop_table('user_projects')

    op.drop_index(op.f('ix_notifications_recipient_id'), table_name='notifications')
    op.drop_column('notifications', 'entity_id')

    if is_postgres:
        op.drop_constraint('fk_comments_parent_id', 'comments', type_='foreignkey')
    op.drop_index(op.f('ix_comments_parent_id'), table_name='comments')
    op.drop_column('comments', 'parent_id')

    if is_postgres:
        op.drop_constraint('fk_posts_repost_of_id', 'posts', type_='foreignkey')
    op.drop_index(op.f('ix_posts_post_type'), table_name='posts')
    op.drop_column('posts', 'repost_of_id')
    op.drop_column('posts', 'reposts_count')
    op.drop_column('posts', 'bookmarks_count')
    op.drop_column('posts', 'comments_count')
    op.drop_column('posts', 'visibility')
    op.drop_column('posts', 'post_type')

    op.drop_column('users', 'last_active_at')
    op.drop_column('users', 'is_verified')
    op.drop_column('users', 'skills')
    op.drop_column('users', 'linkedin_url')
    op.drop_column('users', 'github_url')
    op.drop_column('users', 'website_url')
    op.drop_column('users', 'open_to')
    op.drop_column('users', 'location')
    op.drop_column('users', 'headline')

    op.drop_column('followers', 'note')
    op.drop_column('followers', 'kind')
